package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.example.service.RouteTrackingService
import com.example.ui.components.DailyRouteMapCard
import com.example.ui.components.NotifyTechnicianRouteDialog
import com.example.ui.components.RouteStatusNotesCard
import com.example.ui.components.SmsAlertComposerDialog
import com.example.ui.components.WeeklyScheduleVisualization
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.ScrollableTabRow
import com.example.data.model.Customer
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.model.WeeklyProgressCalculator
import com.example.data.model.WorkOrder
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.CompactRepairWorkOrderRow
import com.example.ui.components.RepairServiceReportDialog
import com.example.ui.components.RepairWorkOrderCard
import com.example.ui.components.RepairWorkOrderTable
import com.example.ui.components.TechnicianProfileDialog
import com.example.ui.components.WorkOrderEditDialog
import com.example.ui.components.computePoolLsiSnapshot
import com.example.ui.components.getTechnicianInitials
import com.example.ui.components.getTechnicianVisualPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.IntentSafety
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val DAYS_OF_WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

private enum class AdminMenuSection(val title: String, val subtitle: String) {
    MENU("Admin Command", "Executive Workspace & Menus"),
    ROUTES("Routes & Dispatch", "Schedule, Fleet GPS & Optimization"),
    TECHS("Team & PINs", "Technicians, Trucks & Credentials"),
    CHEM_LOGS("Chem Logs", "Service Visit Water & Dosage History"),
    CHEMS("Chemicals & Inventory", "Truck Stock, Costs & Products"),
    STRIPE("Stripe & Security", "Master PIN, Billing Links & Keys"),
    REPAIRS("Repairs & Work Orders", "Work Orders & Photo Proof")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminRoutesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val allCustomers by viewModel.allCustomers.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val allRouteStops by viewModel.allRouteStops.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val historyWindowDays by viewModel.historyWindowDays.collectAsState()
    val totalReportCount by viewModel.totalReportCount.collectAsState()
    val allWaterReadings by viewModel.allWaterReadings.collectAsState()
    val allInvoices by viewModel.allInvoices.collectAsState()
    val allChemicals by viewModel.chemicalInventory.collectAsState()
    val allPoolEquipment by viewModel.allPoolEquipment.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val isAdminAuthenticated by viewModel.isAdminAuthenticated.collectAsState()
    val repairsUiState by viewModel.repairsTabUiState.collectAsState()
    val allRouteNotes by viewModel.allRouteNotes.collectAsState()
    val trackingState by RouteTrackingService.trackingState.collectAsState()
    val isDark = LocalIsDarkTheme.current

    var activeSection by remember { mutableStateOf(AdminMenuSection.MENU) }
    BackHandler(enabled = activeSection != AdminMenuSection.MENU) {
        activeSection = AdminMenuSection.MENU
    }
    var adminPinInput by remember { mutableStateOf("") }
    var adminPinError by remember { mutableStateOf<String?>(null) }
    val hasAdminAccess = currentTech.isLead || isAdminAuthenticated
    val activeWoCount = repairsUiState.summary.activeWorkCount

    LaunchedEffect(activeSection) {
        if (activeSection == AdminMenuSection.REPAIRS || activeSection == AdminMenuSection.MENU) {
            viewModel.syncRepairsNow(notifyUser = false)
        } else {
            viewModel.refreshWorkOrders()
        }
    }

    // Route Tab States
    var selectedDay by remember { mutableStateOf(MainViewModel.getTodayDayOfWeek()) }
    var selectedDispatchTechFilter by remember(selectedDay) { mutableStateOf("ALL") }
    var customerToReassign by remember { mutableStateOf<Customer?>(null) }
    var showAssignCustomerDialog by remember { mutableStateOf(false) }
    var showAssignRouteTechDialog by remember { mutableStateOf(false) }
    var showNotifyRouteTechDialog by remember { mutableStateOf(false) }
    var routeNeedsTechNotify by remember(selectedDay) { mutableStateOf(false) }
    val adminStripeConfig by viewModel.stripeConfig.collectAsState()

    // Tech Management & Chem Logs States
    val activeTechnicians = remember(allTechnicians) { allTechnicians.filter { it.isActive } }
    val inactiveTechniciansCount = remember(allTechnicians) { allTechnicians.count { !it.isActive } }
    var showInactiveTechs by remember { mutableStateOf(false) }
    var showAddTechDialog by remember { mutableStateOf(false) }
    var techToEdit by remember { mutableStateOf<Technician?>(null) }
    var techToChangePin by remember { mutableStateOf<Technician?>(null) }
    var techToDelete by remember { mutableStateOf<Technician?>(null) }
    var selectedProfileTech by remember { mutableStateOf<Technician?>(null) }
    var smsTechTarget by remember { mutableStateOf<Technician?>(null) }
    var showTechBulkSmsDialog by remember { mutableStateOf(false) }
    var selectedChemCustomerFilter by remember { mutableStateOf("ALL") }

    // Work Orders / Separate Repair Service Report States
    var showWorkOrderEditDialog by remember { mutableStateOf(false) }
    var editingWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }
    var activeRepairForReport by remember { mutableStateOf<WorkOrder?>(null) }
    var repairsSearchQuery by remember { mutableStateOf("") }
    var repairsPriorityFilter by remember { mutableStateOf("ALL") }
    var repairsTechFilter by remember { mutableStateOf("ALL") }
    var repairsSortMode by remember { mutableStateOf("URGENT_FIRST") }
    var repairsViewMode by remember { mutableStateOf("TABLE") }
    var workOrderPendingDelete by remember { mutableStateOf<WorkOrder?>(null) }
    var proposalPreviewWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }
    var actualsWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }
    var showBillAllReadyConfirm by remember { mutableStateOf(false) }
    var showArchiveAllBilledConfirm by remember { mutableStateOf(false) }
    val activeBranding by viewModel.activeBranding.collectAsState()
    val adminEmailConfig by viewModel.emailConfig.collectAsState()
    val repairContext = LocalContext.current

    if (!hasAdminAccess) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Admin Operations Locked", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enter the Master Administrator PIN or sign in with an Admin/Lead technician account to access Route Dispatch, Credentials, and Chemical Inventory Reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                                adminPinInput = it
                                adminPinError = null
                            }
                        },
                        label = { Text("4-Digit Admin PIN") },
                        placeholder = { Text("••••") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = adminPinError != null,
                        modifier = Modifier.fillMaxWidth().testTag("admin_pin_input")
                    )
                    if (adminPinError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(adminPinError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val verified = viewModel.verifyAdminPin(adminPinInput)
                            if (!verified) {
                                adminPinError = "Incorrect Admin PIN. (Default: 1234)"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_admin_pin_btn")
                    ) {
                        Text("Unlock Admin Portal", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    val customersForSelectedDay = remember(allCustomers, selectedDay) {
        allCustomers
            .filter {
                val d = it.serviceDayOfWeek.trim()
                val s = selectedDay.trim()
                (d.equals(s, ignoreCase = true) || d.startsWith(s.take(3), ignoreCase = true)) && it.isActive
            }
            .sortedWith(
                compareBy<Customer>(
                    { it.assignedTechnician.trim().lowercase() },
                    { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                    { it.name.lowercase() }
                )
            )
    }

    val dayTechnicianRoutePlans = remember(
        customersForSelectedDay,
        allTechnicians,
        allRouteStops,
        allReports,
        selectedDay
    ) {
        val completedIdsForDay = customersForSelectedDay
            .filter { cust ->
                WeeklyProgressCalculator.evaluateStopCompletion(
                    customer = cust,
                    dayOfWeek = selectedDay,
                    allRouteStops = allRouteStops,
                    allReports = allReports
                ).isCheckedOff
            }
            .map { it.id }
            .toSet()
        com.example.util.RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = selectedDay,
            dayCustomers = customersForSelectedDay,
            allTechnicians = allTechnicians,
            completedCustomerIds = completedIdsForDay,
            defaultDepotLat = MainViewModel.DEPOT_LAT,
            defaultDepotLon = MainViewModel.DEPOT_LON,
            defaultDepotLabel = MainViewModel.DEPOT_LABEL,
            defaultDepotAddress = MainViewModel.DEPOT_ADDRESS,
            routeRevisionResolver = { d, t -> viewModel.getRouteRevision(d, t, t) },
            historicalReports = allReports
        )
    }

    val workloadBalancingSuggestions = remember(
        selectedDay,
        dayTechnicianRoutePlans,
        allTechnicians,
        allReports
    ) {
        com.example.util.RouteOptimizer.generateWorkloadBalancingSuggestions(
            dayOfWeek = selectedDay,
            plans = dayTechnicianRoutePlans,
            allTechnicians = allTechnicians,
            historicalReports = allReports
        )
    }

    val filteredCustomersForSelectedDay = remember(
        customersForSelectedDay,
        dayTechnicianRoutePlans,
        selectedDispatchTechFilter
    ) {
        if (selectedDispatchTechFilter == "ALL") {
            dayTechnicianRoutePlans.flatMap { it.assignedStops }
        } else {
            dayTechnicianRoutePlans
                .firstOrNull { WeeklyProgressCalculator.matchesTechnician(it.technicianName, selectedDispatchTechFilter) }
                ?.assignedStops
                ?: customersForSelectedDay.filter {
                    WeeklyProgressCalculator.matchesTechnician(it.assignedTechnician, selectedDispatchTechFilter)
                }
        }
    }

    // Determine current route technician from selected filter or customers
    val currentRouteTech = if (selectedDispatchTechFilter != "ALL") {
        selectedDispatchTechFilter
    } else {
        dayTechnicianRoutePlans.firstOrNull()?.technicianName
            ?: customersForSelectedDay.firstOrNull()?.assignedTechnician?.ifBlank { "Robert Offenbacker" }
            ?: "Robert Offenbacker"
    }

    Box(modifier = modifier.fillMaxSize().testTag("admin_dedicated_screen")) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                AdminCommandTopBar(
                    section = activeSection,
                    adminName = currentTech.name,
                    onBackClick = {
                        if (activeSection != AdminMenuSection.MENU) {
                            activeSection = AdminMenuSection.MENU
                        } else if (!viewModel.navigateBack()) {
                            viewModel.navigateTo(NavigationDestination.ROUTE)
                        }
                    },
                    onOpenMenuClick = { activeSection = AdminMenuSection.MENU },
                    onOpenSettingsClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) },
                    onExitToFieldApp = {
                        if (!viewModel.navigateBack()) {
                            viewModel.navigateTo(NavigationDestination.ROUTE)
                        }
                    }
                )
            },
            bottomBar = {
                AdminBottomNavigationBar(
                    activeSection = activeSection,
                    activeRepairCount = activeWoCount,
                    onSelectSection = { activeSection = it }
                )
            }
        ) { scaffoldPadding ->
            if (activeSection == AdminMenuSection.CHEMS) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(scaffoldPadding)
                ) {
                    ChemicalsScreen(
                        viewModel = viewModel,
                        hasAdminAccess = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                val adminListState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(activeSection) {
                    adminListState.scrollToItem(0)
                }
                LazyColumn(
                    state = adminListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(scaffoldPadding)
                        .padding(horizontal = 16.dp)
                        .testTag("admin_menu_lazy_column"),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(if (activeSection == AdminMenuSection.TECHS) 8.dp else 14.dp)
                ) {
                    if (activeSection == AdminMenuSection.MENU) {
                        // Executive Live Operations Pulse Card
                        item {
                            val activePoolsCount = allCustomers.count { it.isActive }
                            val totalChemEntries = allWaterReadings.size + allReports.size
                            val todayDoneCount = remember(customersForSelectedDay, allRouteStops, allReports, selectedDay) {
                                customersForSelectedDay.count { cust ->
                                    WeeklyProgressCalculator.evaluateStopCompletion(
                                        customer = cust,
                                        dayOfWeek = selectedDay,
                                        allRouteStops = allRouteStops,
                                        allReports = allReports
                                    ).isCheckedOff
                                }
                            }
                            val todayTotalCount = customersForSelectedDay.size
                            val todayProgress = if (todayTotalCount > 0) {
                                todayDoneCount.toFloat() / todayTotalCount.toFloat()
                            } else 0f
                            val todayPct = (todayProgress * 100f).toInt()

                            val receivablesDue = remember(allInvoices) {
                                allInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
                            }
                            val overdueCount = remember(allInvoices) {
                                allInvoices.count { it.status.equals("OVERDUE", ignoreCase = true) }
                            }
                            val lowChemCount = remember(allChemicals) {
                                allChemicals.count { it.quantity <= it.reorderThreshold }
                            }
                            val readyToBillRepairs = repairsUiState.summary.unbilledCount

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isDark) Color(0xFF0A1D3D) else Color(0xFFF0F6FF)
                                ),
                                border = BorderStroke(1.2.dp, Color(0xFF0284C7).copy(alpha = if (isDark) 0.42f else 0.28f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_overview_strip")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    // Compact Header Row: Admin + Fleet Progress + Live Status Pill
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Signed in: ${currentTech.name}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$activePoolsCount pools • $selectedDay $todayDoneCount/$todayTotalCount ($todayPct%) • $totalChemEntries logs",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (trackingState.isTracking) {
                                                Color(0xFF10B981).copy(alpha = if (isDark) 0.22f else 0.15f)
                                            } else if (activeWoCount > 0) {
                                                Color(0xFFF59E0B).copy(alpha = if (isDark) 0.22f else 0.16f)
                                            } else {
                                                Color(0xFF0284C7).copy(alpha = if (isDark) 0.22f else 0.14f)
                                            }
                                        ) {
                                            Text(
                                                text = when {
                                                    trackingState.isTracking -> "GPS LIVE"
                                                    activeWoCount > 0 -> "$activeWoCount Repairs"
                                                    else -> "ALL CLEAR"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.Black,
                                                color = when {
                                                    trackingState.isTracking -> if (isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                                                    activeWoCount > 0 -> if (isDark) Color(0xFFFCD34D) else Color(0xFFD97706)
                                                    else -> if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    LinearProgressIndicator(
                                        progress = { todayProgress },
                                        color = if (todayTotalCount > 0 && todayDoneCount == todayTotalCount) Color(0xFF10B981) else Color(0xFF0284C7),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        gapSize = 0.dp,
                                        drawStopIndicator = {},
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )

                                    // 3 Compact Clickable Executive KPI Tiles
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            onClick = { viewModel.navigateTo(NavigationDestination.INVOICES) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.94f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_kpi_receivables")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Due",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "$%,.0f".format(receivablesDue),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (overdueCount > 0) {
                                                        if (isDark) Color(0xFFFB7185) else Color(0xFFDC2626)
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = { activeSection = AdminMenuSection.REPAIRS },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.94f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_kpi_repairs")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Repairs",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = if (readyToBillRepairs > 0) "$activeWoCount•${readyToBillRepairs}B" else "$activeWoCount",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (activeWoCount > 0 || readyToBillRepairs > 0) {
                                                        if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                                                    } else {
                                                        if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = { activeSection = AdminMenuSection.CHEMS },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.94f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_kpi_low_chems")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Stock",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = if (lowChemCount > 0) "$lowChemCount Low" else "OK",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (lowChemCount > 0) {
                                                        if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
                                                    } else {
                                                        if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    // Compact Live Action Alert Strip (only shown when attention items exist)
                                    if (overdueCount > 0 || readyToBillRepairs > 0 || lowChemCount > 0) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_action_alert_strip"),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (overdueCount > 0) {
                                                Surface(
                                                    onClick = { viewModel.navigateTo(NavigationDestination.INVOICES) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = if (isDark) Color(0xFF4C111E) else Color(0xFFFFE4E6),
                                                    border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.45f))
                                                ) {
                                                    Text(
                                                        text = "$overdueCount Overdue",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isDark) Color(0xFFFDA4AF) else Color(0xFFBE123C),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (readyToBillRepairs > 0) {
                                                Surface(
                                                    onClick = { activeSection = AdminMenuSection.REPAIRS },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = if (isDark) Color(0xFF3B2706) else Color(0xFFFEF3C7),
                                                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f))
                                                ) {
                                                    Text(
                                                        text = "$readyToBillRepairs Ready to Bill",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isDark) Color(0xFFFDE68A) else Color(0xFFB45309),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (lowChemCount > 0) {
                                                Surface(
                                                    onClick = { activeSection = AdminMenuSection.CHEMS },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = if (isDark) Color(0xFF431A09) else Color(0xFFFFEDD5),
                                                    border = BorderStroke(1.dp, Color(0xFFEA580C).copy(alpha = 0.45f))
                                                ) {
                                                    Text(
                                                        text = "$lowChemCount Restock",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Category 1: Operations & Field Menus
                        item {
                            Text(
                                text = "Operations & Field",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        item {
                            val totalChemEntries = allWaterReadings.size + allReports.size
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Routes & Dispatch",
                                        subtitle = "${customersForSelectedDay.size} stops $selectedDay",
                                        icon = Icons.Default.DirectionsCar,
                                        accentColor = Color(0xFF0284C7),
                                        onClick = { activeSection = AdminMenuSection.ROUTES },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_routes")
                                    )
                                    AdminMenuGridCard(
                                        title = "Chem Logs",
                                        subtitle = "$totalChemEntries service water logs",
                                        icon = Icons.Default.WaterDrop,
                                        accentColor = Color(0xFF0891B2),
                                        onClick = { activeSection = AdminMenuSection.CHEM_LOGS },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_chem_logs_space_card")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Repairs & Orders",
                                        subtitle = if (activeWoCount > 0) {
                                            "$activeWoCount active • ${repairsUiState.summary.totalCount} total"
                                        } else if (repairsUiState.summary.totalCount > 0) {
                                            "${repairsUiState.summary.totalCount} work orders logged"
                                        } else {
                                            "Repairs & photo reports"
                                        },
                                        icon = Icons.Default.Build,
                                        accentColor = Color(0xFFD97706),
                                        onClick = { activeSection = AdminMenuSection.REPAIRS },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_repairs")
                                    )
                                    AdminMenuGridCard(
                                        title = "Chemicals & Inventory",
                                        subtitle = "Depot & truck inventory",
                                        icon = Icons.Default.Science,
                                        accentColor = Color(0xFF059669),
                                        onClick = { activeSection = AdminMenuSection.CHEMS },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tab_chems")
                                    )
                                }
                                val activeEstimatesCount = repairsUiState.allOrders.count {
                                    it.estimateBreakdown != null && !it.status.equals("ARCHIVED", ignoreCase = true)
                                }
                                AdminMenuGridCard(
                                    title = "Intelligent Estimating & Proposals",
                                    subtitle = if (activeEstimatesCount > 0) {
                                        "$activeEstimatesCount estimates • Calculator, supplier pricing, signatures & job profitability"
                                    } else {
                                        "Repair estimate calculator, supplier pricing, proposals & work order conversion"
                                    },
                                    icon = Icons.Default.Calculate,
                                    accentColor = Color(0xFF059669),
                                    onClick = { viewModel.openEstimatePage() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_menu_card_intelligent_estimating")
                                )
                            }
                        }

                        // Category 2: Customers, Team & Billing
                        item {
                            Text(
                                text = "Clients, Team & Billing",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        item {
                            val activePoolsCount = allCustomers.count { it.isActive }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Clients CRM",
                                        subtitle = "$activePoolsCount active pool accounts",
                                        icon = Icons.Default.ManageAccounts,
                                        accentColor = Color(0xFF4F46E5),
                                        onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMER_MANAGEMENT) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_open_customer_management_btn")
                                    )
                                    AdminMenuGridCard(
                                        title = "Team & PINs",
                                        subtitle = "${activeTechnicians.size} active techs & trucks",
                                        icon = Icons.Default.Badge,
                                        accentColor = Color(0xFF1D4ED8),
                                        onClick = { activeSection = AdminMenuSection.TECHS },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_techs")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Invoices & Billing",
                                        subtitle = "Monthly billing ledger",
                                        icon = Icons.Default.Paid,
                                        accentColor = Color(0xFF0F766E),
                                        onClick = { viewModel.navigateTo(NavigationDestination.INVOICES) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_invoices")
                                    )
                                    AdminMenuGridCard(
                                        title = "Stripe & Security",
                                        subtitle = "Master PIN & pay links",
                                        icon = Icons.Default.CreditCard,
                                        accentColor = Color(0xFF7C3AED),
                                        onClick = { activeSection = AdminMenuSection.STRIPE },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tab_stripe")
                                    )
                                }
                            }
                        }

                        // Category 3: Portal & System Tools
                        item {
                            Text(
                                text = "Portal & System",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Customer Portal",
                                        subtitle = "Client preview & reports",
                                        icon = Icons.Default.OpenInNew,
                                        accentColor = Color(0xFF0369A1),
                                        onClick = { viewModel.navigateTo(NavigationDestination.PORTAL) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_portal")
                                    )
                                    AdminMenuGridCard(
                                        title = "Switch Tech / PIN",
                                        subtitle = "Profile & PIN keypad",
                                        icon = Icons.Default.Key,
                                        accentColor = Color(0xFF475569),
                                        onClick = { viewModel.navigateTo(NavigationDestination.TECH_LOGIN) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_tech_login")
                                    )
                                }
                                AdminMenuGridCard(
                                    title = "Enterprise Control Center (Health • Cloud • BI • AI)",
                                    subtitle = "Live diagnostics, security, sync, DR, flags, automation & BI",
                                    icon = Icons.Default.Insights,
                                    accentColor = Color(0xFF0F766E),
                                    onClick = { viewModel.navigateTo(NavigationDestination.EXECUTIVE_HUB) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_menu_card_executive_hub")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Hurricane & Storm",
                                        subtitle = "Checklists, alerts & recovery",
                                        icon = Icons.Default.Warning,
                                        accentColor = Color(0xFFDC2626),
                                        onClick = { viewModel.openEnterpriseSuite(0) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_storm")
                                    )
                                    AdminMenuGridCard(
                                        title = "Commercial 64E-9",
                                        subtitle = "Inspections, CPOs & PDFs",
                                        icon = Icons.Default.VerifiedUser,
                                        accentColor = Color(0xFF0284C7),
                                        onClick = { viewModel.openEnterpriseSuite(1) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_commercial_compliance")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Training Academy",
                                        subtitle = "Courses, quizzes & guides",
                                        icon = Icons.Default.School,
                                        accentColor = Color(0xFF059669),
                                        onClick = { viewModel.openEnterpriseSuite(2) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_academy")
                                    )
                                    AdminMenuGridCard(
                                        title = "Unified Comms",
                                        subtitle = "SMS, email, calls & AI reply",
                                        icon = Icons.Default.Chat,
                                        accentColor = Color(0xFF7C3AED),
                                        onClick = { viewModel.openEnterpriseSuite(3) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_unified_comms")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Integrations",
                                        subtitle = "QuickBooks, Stripe, SCP & AI",
                                        icon = Icons.Default.Extension,
                                        accentColor = Color(0xFF0891B2),
                                        onClick = { viewModel.openEnterpriseSuite(4) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_integrations")
                                    )
                                    AdminMenuGridCard(
                                        title = "Document Vault",
                                        subtitle = "E-sign, warranties & SDS",
                                        icon = Icons.Default.Description,
                                        accentColor = Color(0xFFD97706),
                                        onClick = { viewModel.openEnterpriseSuite(5) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_documents")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdminMenuGridCard(
                                        title = "Gemini Pool AI",
                                        subtitle = "Smart chemistry & fleet AI",
                                        icon = Icons.Default.AutoAwesome,
                                        accentColor = Color(0xFF2563EB),
                                        onClick = { viewModel.navigateTo(NavigationDestination.GEMINI_AI) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_ai")
                                    )
                                    AdminMenuGridCard(
                                        title = "Settings & Wi-Fi",
                                        subtitle = "Web server, cloud & backup",
                                        icon = Icons.Default.Settings,
                                        accentColor = Color(0xFF334155),
                                        onClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_menu_card_settings")
                                    )
                                }
                            }
                        }
                    } else if (activeSection == AdminMenuSection.ROUTES) {
                        // ==================== TAB 0: ROUTES & AI DISPATCH ====================
                // Live Technician Fleet GPS Tracking & Breadcrumbs Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                trackingState.isTracking && isDark -> Color(0xFF062C1F)
                                trackingState.isTracking -> Color(0xFFF0FDF4)
                                else -> MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(1.5.dp, if (trackingState.isTracking) Color(0xFF16A34A) else MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_fleet_gps_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(if (trackingState.isTracking) Color(0xFF16A34A) else Color.Gray)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Live Fleet Route Tracking",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            trackingState.isTracking && isDark -> Color(0xFF6EE7B7)
                                            trackingState.isTracking -> Color(0xFF15803D)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when {
                                        trackingState.isTracking && isDark -> Color(0xFF065F46)
                                        trackingState.isTracking -> Color(0xFFDCFCE7)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = if (trackingState.isTracking) "ACTIVE SHIFT" else "STANDBY",
                                        color = when {
                                            trackingState.isTracking && isDark -> Color(0xFF6EE7B7)
                                            trackingState.isTracking -> Color(0xFF15803D)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Technician: ${trackingState.technicianName} (ID: ${trackingState.technicianId}) • ${"%.2f".format(java.util.Locale.US, trackingState.totalDistanceMiles)} miles logged today",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = "${trackingState.cloudSharingStatus.label} • Speed: ${trackingState.currentSpeedMph.toInt()} mph • Retained: ${trackingState.waypoints.size}/${trackingState.maxRetainedWaypoints} pts (${trackingState.retentionWindowMinutes / 60}h window)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                FilterChip(
                                    selected = trackingState.isLocationSharingEnabled,
                                    onClick = {
                                        RouteTrackingService.setLocationSharingEnabled(!trackingState.isLocationSharingEnabled)
                                    },
                                    label = {
                                        Text(
                                            text = if (trackingState.isLocationSharingEnabled) "Cloud Share ON" else "Cloud Share PAUSED",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                                com.example.service.WaypointRetentionPreset.entries.forEach { preset ->
                                    val isPresetSelected = trackingState.maxRetainedWaypoints == preset.maxWaypoints
                                    FilterChip(
                                        selected = isPresetSelected,
                                        onClick = { RouteTrackingService.setRetentionPreset(preset) },
                                        label = {
                                            Text(
                                                text = "${preset.retentionWindowMinutes / 60}h/${preset.maxWaypoints} pts",
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }

                            // Visual Route Breadcrumb Canvas Map
                            if (trackingState.waypoints.size > 1) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Recorded GPS Route Path (${trackingState.waypoints.size} waypoints):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF15803D)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(90.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFE2E8F0))
                                ) {
                                    val points = trackingState.waypoints
                                    val minLat = points.minOf { it.latitude }
                                    val maxLat = points.maxOf { it.latitude }
                                    val minLng = points.minOf { it.longitude }
                                    val maxLng = points.maxOf { it.longitude }

                                    val latRange = (maxLat - minLat).coerceAtLeast(0.0001)
                                    val lngRange = (maxLng - minLng).coerceAtLeast(0.0001)

                                    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                                        val w = size.width
                                        val h = size.height

                                        for (i in 0 until points.size - 1) {
                                            val p1 = points[i]
                                            val p2 = points[i + 1]

                                            val x1 = ((p1.longitude - minLng) / lngRange * w).toFloat()
                                            val y1 = (h - ((p1.latitude - minLat) / latRange * h)).toFloat()

                                            val x2 = ((p2.longitude - minLng) / lngRange * w).toFloat()
                                            val y2 = (h - ((p2.latitude - minLat) / latRange * h)).toFloat()

                                            drawLine(
                                                color = Color(0xFF0284C7),
                                                start = Offset(x1, y1),
                                                end = Offset(x2, y2),
                                                strokeWidth = 4f
                                            )
                                        }

                                        // Draw current position pulsing dot
                                        val latest = points.last()
                                        val curX = ((latest.longitude - minLng) / lngRange * w).toFloat()
                                        val curY = (h - ((latest.latitude - minLat) / latRange * h)).toFloat()
                                        drawCircle(
                                            color = Color(0xFF16A34A),
                                            radius = 6f,
                                            center = Offset(curX, curY)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Weekly Schedule Route Distribution Chart
                item {
                    WeeklyScheduleVisualization(
                        allCustomers = allCustomers,
                        selectedDay = selectedDay,
                        onSelectDay = { day -> selectedDay = day }
                    )
                }

                // Weekday Selector
                item {
                    Column {
                        Text(
                            text = "Service Weekday",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(DAYS_OF_WEEK) { day ->
                                val count = allCustomers.count {
                                    val d = it.serviceDayOfWeek.trim()
                                    val s = day.trim()
                                    (d.equals(s, ignoreCase = true) || d.startsWith(s.take(3), ignoreCase = true)) && it.isActive
                                }
                                val isSelected = day == selectedDay

                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedDay = day },
                                    label = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = day.take(3),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Surface(
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                                shape = CircleShape,
                                                modifier = Modifier.size(18.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = count.toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 9.sp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                // Technician Dispatch Selector & Independent Per-Technician Route Plans
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$selectedDay Dispatch by Technician",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            if (dayTechnicianRoutePlans.size > 1 && selectedDispatchTechFilter == "ALL") {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "${dayTechnicianRoutePlans.size} Independent Routes",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("admin_dispatch_tech_selector")
                        ) {
                            item {
                                val isAllSelected = selectedDispatchTechFilter == "ALL"
                                FilterChip(
                                    selected = isAllSelected,
                                    onClick = { selectedDispatchTechFilter = "ALL" },
                                    label = {
                                        Text(
                                            text = "Company Overview (${customersForSelectedDay.size})",
                                            fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                )
                            }
                            items(dayTechnicianRoutePlans, key = { it.technicianId }) { plan ->
                                val isTechSelected = selectedDispatchTechFilter != "ALL" &&
                                    WeeklyProgressCalculator.matchesTechnician(plan.technicianName, selectedDispatchTechFilter)
                                FilterChip(
                                    selected = isTechSelected,
                                    onClick = { selectedDispatchTechFilter = plan.technicianName },
                                    label = {
                                        Text(
                                            text = "${plan.technicianName} (${plan.completedStopCount}/${plan.assignedStops.size})",
                                            fontWeight = if (isTechSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                )
                            }
                        }

                        // Independent Per-Technician Route Cards
                        dayTechnicianRoutePlans
                            .filter { plan ->
                                selectedDispatchTechFilter == "ALL" ||
                                    WeeklyProgressCalculator.matchesTechnician(plan.technicianName, selectedDispatchTechFilter)
                            }
                            .forEach { plan ->
                                val opt = plan.optimizationResult
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_tech_route_plan_${plan.technicianId}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                    ),
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${plan.dayOfWeek} · ${plan.technicianName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = "${plan.assignedStops.size} assigned pools • Independent route optimization • ${plan.completedStopCount}/${plan.assignedStops.size} done",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.optimizeRouteForDay(
                                                        dayOfWeek = selectedDay,
                                                        sourceCustomers = plan.assignedStops,
                                                        targetTechnicianName = plan.technicianName
                                                    )
                                                    routeNeedsTechNotify = true
                                                },
                                                enabled = plan.assignedStops.size >= 2,
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier.height(36.dp)
                                            ) {
                                                Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Optimize", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Start: ${plan.startLabel} (${plan.startAddress}) • ${"%.1f".format(Locale.US, opt.totalDistanceMiles)} road mi • Return ${"%.1f".format(Locale.US, opt.returnToDepotDistanceMiles)} mi (${opt.returnToDepotDriveMinutes}m)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Drive ${opt.drivingMinutes}m • Traffic +${opt.trafficDelayMinutes}m • Service ${opt.serviceMinutes / 60}h ${opt.serviceMinutes % 60}m (Std ${opt.standardServiceMinutes}m → Learned ${opt.learnedServiceMinutes}m) • Breaks ${opt.breakMinutes}m • Est. EOD ${opt.estimatedEndOfDayTimeFormatted}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (opt.exceedsWorkingHours) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${opt.routingSource.label} • Tech ID: ${plan.technicianId} • Rev #${plan.routeRevision % 10000}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (opt.invalidCoordinateCount > 0) {
                                            Text(
                                                text = "Needs Address Verification: ${opt.invalidCoordinateCount} stop(s) have unverified/missing GPS coordinates (+${opt.invalidCoordinateCount * 15}m fallback buffer • Incomplete ETA)",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFD97706)
                                            )
                                        }
                                        val totalShiftMins = opt.drivingMinutes + opt.trafficDelayMinutes + opt.serviceMinutes + opt.breakMinutes
                                        val capacityFraction = (totalShiftMins / 480f).coerceIn(0f, 1.25f)
                                        val densityLabel = when {
                                            opt.exceedsWorkingHours || totalShiftMins > 480 -> "Over 8h Limit"
                                            totalShiftMins >= 360 || plan.assignedStops.size >= 10 -> "High Density"
                                            else -> "Balanced Load"
                                        }
                                        val densityColor = when {
                                            opt.exceedsWorkingHours || totalShiftMins > 480 -> Color(0xFFDC2626)
                                            totalShiftMins >= 360 || plan.assignedStops.size >= 10 -> Color(0xFFD97706)
                                            else -> Color(0xFF059669)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Shift Capacity • ${totalShiftMins / 60}h ${totalShiftMins % 60}m / 8h (${(capacityFraction * 100f).roundToInt()}%)",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = densityColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = densityLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = densityColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { capacityFraction.coerceIn(0f, 1f) },
                                            color = densityColor,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                        )
                                    }
                                }
                            }

                        if (workloadBalancingSuggestions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_workload_balancing_card"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                                ),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Intelligent Workload Balancing Recommendations (${workloadBalancingSuggestions.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Suggestions consider working hours, drive time, learned service duration, and technician qualifications. Requires administrator approval.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    workloadBalancingSuggestions.forEach { suggestion ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Move ${suggestion.customer.name} (${suggestion.serviceDurationMinutes}m est. service)",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        val qualLabel = if (suggestion.requiresLeadQualification) {
                                                            "Lead/Commercial Qualified"
                                                        } else {
                                                            "Standard Qualification"
                                                        }
                                                        Text(
                                                            text = "${suggestion.fromTechnicianName} → ${suggestion.toTechnicianName} • $qualLabel",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Button(
                                                        onClick = {
                                                            viewModel.approveWorkloadReassignmentSuggestion(suggestion)
                                                            routeNeedsTechNotify = true
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        modifier = Modifier
                                                            .height(34.dp)
                                                            .testTag("approve_reassignment_${suggestion.customer.id}")
                                                    ) {
                                                        Text("Approve", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "${suggestion.fromTechnicianName}: ${suggestion.fromTechBeforeShiftMinutes}m (${suggestion.fromTechBeforeEod}) → ${suggestion.fromTechAfterShiftMinutes}m (${suggestion.fromTechAfterEod})",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "${suggestion.toTechnicianName}: ${suggestion.toTechBeforeShiftMinutes}m (${suggestion.toTechBeforeEod}) → ${suggestion.toTechAfterShiftMinutes}m (${suggestion.toTechAfterEod}) • Combined: ${suggestion.beforeTotalMileage} → ${suggestion.afterTotalMileage} mi",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = suggestion.reason,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Predictive Service Duration Intelligence (Standard Estimate vs. Historical Learned Estimate)
                        val durationSummary = remember(allCustomers, allReports, allTechnicians) {
                            com.example.util.RouteOptimizer.summarizePortfolioServiceDurations(
                                customers = allCustomers,
                                historicalReports = allReports,
                                allTechnicians = allTechnicians
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_predictive_duration_card"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Predictive Service Duration (Standard vs. Learned)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Historical visits, seasonal conditions, equipment & technician pace",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { viewModel.navigateTo(NavigationDestination.GEMINI_AI) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("admin_open_ai_dispatch_btn")
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("AI Dispatch", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Table Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Pool Type",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    Text(
                                        text = "Standard",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        text = "Learned",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                durationSummary.archetypeRows.forEach { row ->
                                    val delta = row.varianceMinutes
                                    val deltaStr = if (delta >= 0) "+${delta}m" else "${delta}m"
                                    val learnedColor = when {
                                        delta >= 5 -> Color(0xFFD97706)
                                        delta <= -4 -> Color(0xFF059669)
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (row.customerCount > 0) "${row.archetypeLabel} (${row.customerCount})" else row.archetypeLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1.4f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${row.standardEstimateMinutes} min",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                        Text(
                                            text = "${row.learnedEstimateMinutes} min ($deltaStr)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = learnedColor,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                    }
                                }

                                if (durationSummary.longerThanExpectedCustomers.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    Text(
                                        text = "Consistently Taking Longer Than Expected (${durationSummary.longerThanExpectedCustomers.size}):",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706)
                                    )
                                    durationSummary.longerThanExpectedCustomers.take(3).forEach { (cust, pred) ->
                                        Text(
                                            text = "• ${cust.name} (${cust.serviceDayOfWeek}): ${pred.standardEstimateMinutes}m std → ${pred.learnedEstimateMinutes}m learned (${pred.factorBreakdownLabel})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Interactive Google Maps Route Scheduling Map (Markers + Optimized Pathing)
                item {
                    val dayTechObj = allTechnicians.find {
                        WeeklyProgressCalculator.matchesTechnician(it.name, currentRouteTech)
                    }
                    val adminStartLat = dayTechObj?.startLat?.takeIf { it.isFinite() && it != 0.0 }
                        ?: MainViewModel.DEPOT_LAT
                    val adminStartLon = dayTechObj?.startLon?.takeIf { it.isFinite() && it != 0.0 }
                        ?: MainViewModel.DEPOT_LON
                    val adminStartLabel = if (dayTechObj?.startLat != null && dayTechObj.startLon != null) {
                        "${dayTechObj.name.split(" ").firstOrNull().orEmpty().ifBlank { "Tech" }} Home Start"
                    } else {
                        MainViewModel.DEPOT_LABEL
                    }
                    val adminStartAddress = if (dayTechObj?.startLat != null && dayTechObj.startLon != null) {
                        dayTechObj.homeAddress.ifBlank { "Custom Home Start" }
                    } else {
                        MainViewModel.DEPOT_ADDRESS
                    }
                    LaunchedEffect(allCustomers.size) {
                        if (allCustomers.isNotEmpty()) {
                            viewModel.autoAuditCustomerPinsIfNeeded()
                        }
                    }
                    DailyRouteMapCard(
                        selectedDay = selectedDay,
                        stops = filteredCustomersForSelectedDay,
                        allCustomers = allCustomers,
                        trackingState = trackingState,
                        startLat = adminStartLat,
                        startLon = adminStartLon,
                        startLabel = adminStartLabel,
                        startAddress = adminStartAddress,
                        onSelectCustomerProfile = { customer -> viewModel.openCustomerProfile(customer) },
                        onStartService = { customer -> viewModel.startServiceForCustomer(customer) },
                        onOptimizeRoute = {
                            viewModel.optimizeRouteForDay(
                                dayOfWeek = selectedDay,
                                sourceCustomers = filteredCustomersForSelectedDay,
                                targetTechnicianName = selectedDispatchTechFilter.takeIf { it != "ALL" }
                            )
                            routeNeedsTechNotify = true
                        },
                        onMoveStopUp = { customer ->
                            viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = true)
                            routeNeedsTechNotify = true
                        },
                        onMoveStopDown = { customer ->
                            viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = false)
                            routeNeedsTechNotify = true
                        },
                        onReassignDay = { customer -> customerToReassign = customer },
                        schedulingTitle = if (selectedDispatchTechFilter == "ALL") {
                            "$selectedDay Route Schedule Map (All Techs)"
                        } else {
                            "$selectedDay · $selectedDispatchTechFilter Route Map"
                        }
                    )
                }

                // Synced Field Route Notes & Dispatch Updates Card
                item {
                    RouteStatusNotesCard(
                        selectedDay = selectedDay,
                        notes = allRouteNotes,
                        isAdminView = true,
                        onPostNote = { tag, msg ->
                            viewModel.addRouteStatusNote(
                                dayOfWeek = selectedDay,
                                statusTag = tag,
                                message = msg,
                                source = "android_admin"
                            )
                        },
                        onToggleResolved = { noteId -> viewModel.toggleRouteNoteResolved(noteId) },
                        onDeleteNote = { noteId -> viewModel.deleteRouteStatusNote(noteId) },
                        defaultExpandedList = true
                    )
                }

                // Route Technician Assignment & Dispatch Notification Card
                item {
                    val assignedTechObj = allTechnicians.find {
                        WeeklyProgressCalculator.matchesTechnician(it.name, currentRouteTech)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        border = if (routeNeedsTechNotify) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$selectedDay Assigned Field Technician",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = currentRouteTech,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (assignedTechObj != null && (assignedTechObj.truckNumber.isNotBlank() || assignedTechObj.phone.isNotBlank())) {
                                        Text(
                                            text = listOfNotNull(
                                                assignedTechObj.truckNumber.takeIf { it.isNotBlank() },
                                                assignedTechObj.phone.takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (routeNeedsTechNotify) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Updated",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = { showAssignRouteTechDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("assign_route_tech_button")
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Assign Tech", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { showNotifyRouteTechDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("notify_tech_route_button")
                                ) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Notify Tech", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${customersForSelectedDay.size} Scheduled Pool Stops",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Total: ${"%,d".format(customersForSelectedDay.sumOf { it.poolGallons })} gal",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Stop Sequence Section Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$selectedDay Stop Sequence",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        FilledTonalButton(
                            onClick = { showAssignCustomerDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Account", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (filteredCustomersForSelectedDay.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No stops scheduled for $selectedDay",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap 'Add Account' above to assign pools to this weekday.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(filteredCustomersForSelectedDay, key = { _, c -> c.id }) { index, customer ->
                        val sameTechStops = remember(filteredCustomersForSelectedDay, customer.assignedTechnician) {
                            filteredCustomersForSelectedDay.filter {
                                WeeklyProgressCalculator.matchesTechnician(it.assignedTechnician, customer.assignedTechnician)
                            }
                        }
                        val techStopIndex = sameTechStops.indexOfFirst { it.id == customer.id }.coerceAtLeast(0)
                        var dragOffsetY by remember(customer.id) { mutableFloatStateOf(0f) }
                        var isDraggingStop by remember(customer.id) { mutableStateOf(false) }
                        var cardHeightPx by remember(customer.id) { mutableIntStateOf(180) }

                        RouteStopAdminCard(
                            customer = customer,
                            stopNumber = if (selectedDispatchTechFilter == "ALL") techStopIndex + 1 else index + 1,
                            isFirst = techStopIndex == 0,
                            isLast = techStopIndex == sameTechStops.size - 1,
                            isDragging = isDraggingStop,
                            dragOffsetY = dragOffsetY,
                            onMeasuredHeightPx = { h -> if (h > 40) cardHeightPx = h },
                            onDragDelta = { deltaY ->
                                isDraggingStop = true
                                dragOffsetY += deltaY
                            },
                            onDragEnd = {
                                val stridePx = (cardHeightPx + 24).coerceAtLeast(90)
                                val deltaSlots = (dragOffsetY / stridePx.toFloat()).roundToInt()
                                val targetIdx = (techStopIndex + deltaSlots).coerceIn(0, (sameTechStops.size - 1).coerceAtLeast(0))
                                if (targetIdx != techStopIndex && sameTechStops.size > 1) {
                                    val mutable = sameTechStops.toMutableList()
                                    val moved = mutable.removeAt(techStopIndex)
                                    mutable.add(targetIdx, moved)
                                    val resolvedTech = customer.assignedTechnician.ifBlank { null }
                                    viewModel.reorderCustomerStops(
                                        dayOfWeek = selectedDay,
                                        orderedCustomerIds = mutable.map { it.id },
                                        technicianName = resolvedTech,
                                        expectedRouteRevision = resolvedTech?.let { t ->
                                            viewModel.getRouteRevision(selectedDay, t, t)
                                        }
                                    )
                                    routeNeedsTechNotify = true
                                }
                                dragOffsetY = 0f
                                isDraggingStop = false
                            },
                            onDragCancel = {
                                dragOffsetY = 0f
                                isDraggingStop = false
                            },
                            onMoveUp = {
                                if (techStopIndex > 0) {
                                    viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = true)
                                    routeNeedsTechNotify = true
                                }
                            },
                            onMoveDown = {
                                if (techStopIndex < sameTechStops.size - 1) {
                                    viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = false)
                                    routeNeedsTechNotify = true
                                }
                            },
                            onReassignDay = {
                                customerToReassign = customer
                            },
                            onCardClick = {
                                viewModel.openCustomerProfile(customer)
                            }
                        )
                    }
                }
            } else if (activeSection == AdminMenuSection.TECHS) {
                // ==================== TAB 1: TECHNICIANS & PINS ====================
                val displayedTechnicians = if (showInactiveTechs) allTechnicians else activeTechnicians
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Field Service Technicians",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${activeTechnicians.size} active technician${if (activeTechnicians.size == 1) "" else "s"} & 4-digit PINs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(
                                    onClick = { showTechBulkSmsDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .testTag("sms_all_techs_button")
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = "Text Technicians", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("SMS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { showAddTechDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Add Tech", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        if (inactiveTechniciansCount > 0) {
                            FilterChip(
                                selected = showInactiveTechs,
                                onClick = { showInactiveTechs = !showInactiveTechs },
                                label = {
                                    Text(
                                        text = if (showInactiveTechs) {
                                            "Hide Inactive ($inactiveTechniciansCount)"
                                        } else {
                                            "Show Inactive ($inactiveTechniciansCount)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.testTag("toggle_inactive_techs_chip")
                            )
                        }
                    }
                }

                val activeLeadCount = activeTechnicians.count { it.isLead }
                items(displayedTechnicians, key = { it.id }) { tech ->
                    val canDeleteTech = !(tech.isLead && tech.isActive && activeLeadCount <= 1)
                    TechnicianAdminCard(
                        technician = tech,
                        allCustomers = allCustomers,
                        allRouteStops = allRouteStops,
                        allReports = allReports,
                        canDelete = canDeleteTech,
                        onOpenProfile = { selectedProfileTech = tech },
                        onOpenTechRoute = {
                            viewModel.setRouteTechFilter(tech.name)
                            viewModel.navigateTo(NavigationDestination.ROUTE)
                        },
                        onSendSms = { smsTechTarget = tech },
                        onEdit = { techToEdit = tech },
                        onChangePin = { techToChangePin = tech },
                        onDelete = { techToDelete = tech }
                    )
                }
            } else if (activeSection == AdminMenuSection.CHEM_LOGS) {
                // ==================== TAB 2: CHEM LOGS SPACE ====================
                item {
                    AdminChemLogsSpaceSection(
                        allCustomers = allCustomers,
                        allWaterReadings = allWaterReadings,
                        allReports = allReports,
                        selectedCustomerId = selectedChemCustomerFilter,
                        onSelectCustomerId = { selectedChemCustomerFilter = it },
                        onLogWaterChemistry = { cust -> viewModel.openWaterChemistryForCustomer(cust) },
                        onOpenCustomerProfile = { cust -> viewModel.openCustomerProfile(cust) },
                        historyWindowDays = historyWindowDays,
                        totalReportCount = totalReportCount,
                        onSetHistoryWindowDays = { days -> viewModel.setHistoryWindowDays(days) }
                    )
                }
            } else if (activeSection == AdminMenuSection.STRIPE) {
                // ==================== TAB 4: STRIPE BILLING & PAYMENTS ====================
                item {
                    AdminStripeSection(
                        viewModel = viewModel,
                        allCustomers = allCustomers
                    )
                }
            } else if (activeSection == AdminMenuSection.REPAIRS) {
                // ==================== TAB 5: REPAIRS, WORK ORDERS & SEPARATE REPAIR REPORTS ====================
                val woSummary = repairsUiState.summary
                val woSync = repairsUiState.syncState
                val activeFilter = repairsUiState.selectedStatusFilter
                val urgentActiveCount = repairsUiState.allOrders.count {
                    it.priority.equals("Urgent", ignoreCase = true) &&
                        it.status != "COMPLETED" && it.status != "BILLED" && it.status != "ARCHIVED"
                }
                val readyToBillOrders = repairsUiState.allOrders.filter {
                    it.status.equals("COMPLETED", ignoreCase = true) && it.isRepairReportCompleteReady()
                }
                val techWorkloadList = run {
                    val activeOrderTechNames = repairsUiState.allOrders
                        .filter { it.status != "COMPLETED" && it.status != "BILLED" && it.status != "ARCHIVED" }
                        .map { it.assignedTechnician }
                    val names = (activeTechnicians.map { it.name } + activeOrderTechNames)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                    names.map { name ->
                        val activeForTech = repairsUiState.allOrders.count {
                            it.assignedTechnician.equals(name, ignoreCase = true) &&
                                it.status != "COMPLETED" && it.status != "BILLED" && it.status != "ARCHIVED"
                        }
                        name to activeForTech
                    }
                }
                val displayedOrders = run {
                    val q = repairsSearchQuery.trim().lowercase(java.util.Locale.US)
                    val prioFiltered = repairsUiState.filteredOrders.filter { wo ->
                        val prioOk = repairsPriorityFilter == "ALL" ||
                            wo.priority.equals(repairsPriorityFilter, ignoreCase = true)
                        val techOk = repairsTechFilter == "ALL" ||
                            wo.assignedTechnician.equals(repairsTechFilter, ignoreCase = true)
                        val queryOk = q.isEmpty() ||
                            wo.customerName.lowercase(java.util.Locale.US).contains(q) ||
                            wo.category.lowercase(java.util.Locale.US).contains(q) ||
                            wo.assignedTechnician.lowercase(java.util.Locale.US).contains(q) ||
                            wo.notes.lowercase(java.util.Locale.US).contains(q) ||
                            wo.id.lowercase(java.util.Locale.US).contains(q) ||
                            wo.effectiveReport().partsReplaced.lowercase(java.util.Locale.US).contains(q)
                        prioOk && techOk && queryOk
                    }
                    fun priorityWeight(p: String): Int = when (p.lowercase(java.util.Locale.US)) {
                        "urgent" -> 0
                        "high" -> 1
                        else -> 2
                    }
                    fun statusWeight(s: String): Int = when (s.uppercase(java.util.Locale.US)) {
                        "IN_PROGRESS" -> 0
                        "OPEN" -> 1
                        "SCHEDULED" -> 2
                        "COMPLETED" -> 3
                        else -> 4
                    }
                    when (repairsSortMode) {
                        "URGENT_FIRST" -> prioFiltered.sortedWith(
                            compareBy<WorkOrder>({ statusWeight(it.status) }, { priorityWeight(it.priority) })
                                .thenByDescending { it.createdAt }
                        )
                        "SOONEST" -> prioFiltered.sortedWith(
                            compareBy<WorkOrder> { it.scheduledDate.ifBlank { "9999-12-31" } }
                                .thenBy { priorityWeight(it.priority) }
                        )
                        "HIGHEST_EST" -> prioFiltered.sortedByDescending { it.estimate }
                        else -> prioFiltered.sortedByDescending { it.createdAt }
                    }
                }

                // Branded Repairs Command Hero Banner
                item {
                    val isDarkRepairs = com.example.ui.theme.LocalIsDarkTheme.current
                    val repairsHeroGradient = com.example.ui.theme.resolveCardHeroGradientColors(
                        com.example.ui.theme.LocalAppThemeMode.current,
                        isDarkRepairs
                    )
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(repairsHeroGradient))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "REPAIR DISPATCH COMMAND",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                letterSpacing = 0.9.sp
                                            ),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFBAE6FD)
                                        )
                                        Text(
                                            text = "Repairs & Work Orders",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${woSummary.activeWorkCount} active • ${woSummary.completedCount} ready to bill • $${String.format(java.util.Locale.US, "%,.0f", woSummary.activePipelineTotal)} open pipeline",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Button(
                                            onClick = { viewModel.openEstimatePage() },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF10B981),
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .heightIn(min = 42.dp)
                                                .testTag("admin_open_smart_estimator_btn")
                                        ) {
                                            Text("Smart Estimate", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Button(
                                            onClick = {
                                                editingWorkOrder = null
                                                showWorkOrderEditDialog = true
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color(0xFF0C4A6E)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .heightIn(min = 42.dp)
                                                .testTag("admin_add_work_order_btn")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("New Repair", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }

                                // Live 4-Stage Pipeline Progress Bar
                                if (woSummary.totalCount > 0) {
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color.White.copy(alpha = 0.18f)),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (woSummary.openAndScheduledCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(woSummary.openAndScheduledCount.toFloat())
                                                        .fillMaxHeight()
                                                        .background(Color(0xFF38BDF8))
                                                )
                                            }
                                            if (woSummary.inProgressCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(woSummary.inProgressCount.toFloat())
                                                        .fillMaxHeight()
                                                        .background(Color(0xFF818CF8))
                                                )
                                            }
                                            if (woSummary.completedCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(woSummary.completedCount.toFloat())
                                                        .fillMaxHeight()
                                                        .background(Color(0xFF34D399))
                                                )
                                            }
                                            if (woSummary.billedCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(woSummary.billedCount.toFloat())
                                                        .fillMaxHeight()
                                                        .background(Color(0xFFCBD5E1))
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Open ${woSummary.openAndScheduledCount}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = Color(0xFFBAE6FD), fontWeight = FontWeight.Bold)
                                            Text("Active ${woSummary.inProgressCount}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = Color(0xFFC7D2FE), fontWeight = FontWeight.Bold)
                                            Text("Ready ${woSummary.completedCount}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = Color(0xFFA7F3D0), fontWeight = FontWeight.Bold)
                                            Text("Billed ${woSummary.billedCount}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = Color(0xFFE2E8F0), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (urgentActiveCount > 0) {
                                    Surface(
                                        onClick = {
                                            repairsPriorityFilter = if (repairsPriorityFilter == "Urgent") "ALL" else "Urgent"
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFDC2626).copy(alpha = 0.28f),
                                        border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.65f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.LocalFireDepartment,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFECACA),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "$urgentActiveCount Urgent Repair${if (urgentActiveCount == 1) "" else "s"} Needs Priority Dispatch",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White
                                                )
                                            }
                                            Text(
                                                text = if (repairsPriorityFilter == "Urgent") "Clear" else "Filter →",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFFFDE68A)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Unified Data-Source & Sync Status Strip
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_repairs_sync_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (woSync.isSyncing) Icons.Default.Sync else Icons.Default.CloudDone,
                                    contentDescription = "Sync status",
                                    tint = if (woSync.lastError != null) Color(0xFFD97706) else Color(0xFF059669),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (woSync.isSyncing) {
                                            "Reconciling Firestore & local storage…"
                                        } else {
                                            "${woSync.source.label} • ${woSummary.totalCount} total"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subText = woSync.lastError ?: if (woSync.lastSyncedAtMillis > 0L) {
                                        val timeLabel = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US)
                                            .format(java.util.Date(woSync.lastSyncedAtMillis))
                                        "Last verified $timeLabel • ${woSummary.openAndScheduledCount} open/scheduled"
                                    } else {
                                        "${woSummary.openAndScheduledCount} open/scheduled • ${woSummary.inProgressCount} in progress"
                                    }
                                    Text(
                                        text = subText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = { viewModel.syncRepairsNow(notifyUser = true) },
                                enabled = !woSync.isSyncing,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_repairs_sync_now_btn")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Sync repairs", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sync", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Unified 4-KPI Summary Strip (1:1 parity with Admin Website)
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_repairs_kpi_strip")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RepairKpiTile(
                                label = "Open / Scheduled",
                                value = "${woSummary.openAndScheduledCount}",
                                accent = Color(0xFF0284C7),
                                icon = Icons.Default.Schedule,
                                selected = activeFilter == "OPEN_OR_SCHEDULED",
                                onClick = { viewModel.setRepairsStatusFilter("OPEN_OR_SCHEDULED") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("repairs_kpi_open_scheduled")
                            )
                            RepairKpiTile(
                                label = "In Progress",
                                value = "${woSummary.inProgressCount}",
                                accent = Color(0xFF4F46E5),
                                icon = Icons.Default.PlayArrow,
                                selected = activeFilter == "IN_PROGRESS",
                                onClick = { viewModel.setRepairsStatusFilter("IN_PROGRESS") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("repairs_kpi_in_progress")
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RepairKpiTile(
                                label = "Ready to Bill (${woSummary.completedCount})",
                                value = "$${String.format(java.util.Locale.US, "%,.0f", woSummary.readyToBillTotal)}",
                                accent = Color(0xFF059669),
                                icon = Icons.Default.Receipt,
                                selected = activeFilter == "COMPLETED",
                                onClick = { viewModel.setRepairsStatusFilter("COMPLETED") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("repairs_kpi_ready_to_bill")
                            )
                            RepairKpiTile(
                                label = "Total Pipeline (${woSummary.totalCount})",
                                value = "$${String.format(java.util.Locale.US, "%,.0f", woSummary.totalPipelineValue)}",
                                accent = Color(0xFFD97706),
                                icon = Icons.Default.TrendingUp,
                                selected = activeFilter == "ALL",
                                onClick = { viewModel.setRepairsStatusFilter("ALL") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("repairs_kpi_total_pipeline")
                            )
                        }
                    }
                }

                // Portfolio Intelligent Estimating & Actual vs. Estimated Profitability Scorecard
                if (hasAdminAccess && repairsUiState.allOrders.any { it.estimateBreakdown != null && !it.status.equals("ARCHIVED", ignoreCase = true) }) {
                    item(key = "repairs_estimating_portfolio_scorecard") {
                        val portfolioVariance = remember(repairsUiState.allOrders, allInvoices) {
                            com.example.util.IntelligentEstimatingEngine.calculatePortfolioVariance(
                                workOrders = repairsUiState.allOrders,
                                invoices = allInvoices
                            )
                        }
                        com.example.ui.components.EstimatingPortfolioScorecardCard(
                            summary = portfolioVariance,
                            onOpenNewEstimate = { viewModel.openIntelligentEstimator() },
                            onSelectJobVariance = { jv ->
                                actualsWorkOrder = repairsUiState.allOrders.firstOrNull { it.id == jv.workOrderId }
                            }
                        )
                    }
                }

                // Live Search Bar + Priority & Sort Controls
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = repairsSearchQuery,
                            onValueChange = { repairsSearchQuery = it },
                            placeholder = { Text("Search customer, repair type, tech, parts, or #ID…", fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (repairsSearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { repairsSearchQuery = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("repairs_search_input")
                        )

                        val filterChips = listOf(
                            "ALL" to "Active (${woSummary.nonArchivedCount})",
                            "OPEN_OR_SCHEDULED" to "Open / Sched (${woSummary.openAndScheduledCount})",
                            "OPEN" to "Open (${woSummary.openCount})",
                            "SCHEDULED" to "Scheduled (${woSummary.scheduledCount})",
                            "IN_PROGRESS" to "In Progress (${woSummary.inProgressCount})",
                            "COMPLETED" to "Completed (${woSummary.completedCount})",
                            "BILLED" to "Billed (${woSummary.billedCount})",
                            "ARCHIVED" to "Archived (${woSummary.archivedCount})"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(filterChips) { (key, label) ->
                                FilterChip(
                                    selected = activeFilter == key,
                                    onClick = { viewModel.setRepairsStatusFilter(key) },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("repairs_filter_${key.lowercase(java.util.Locale.US)}")
                                )
                            }
                        }

                        // Priority, View Mode & Sort Quick Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                AssistChip(
                                    onClick = { repairsViewMode = if (repairsViewMode == "TABLE") "CARDS" else "TABLE" },
                                    label = {
                                        Text(
                                            text = if (repairsViewMode == "TABLE") "View: Table" else "View: Cards",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (repairsViewMode == "TABLE") Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("repairs_view_mode_toggle")
                                )
                            }
                            item {
                                val nextSort = when (repairsSortMode) {
                                    "URGENT_FIRST" -> "SOONEST"
                                    "SOONEST" -> "HIGHEST_EST"
                                    "HIGHEST_EST" -> "NEWEST"
                                    else -> "URGENT_FIRST"
                                }
                                val sortLabel = when (repairsSortMode) {
                                    "URGENT_FIRST" -> "Sort: Urgent First"
                                    "SOONEST" -> "Sort: Soonest Date"
                                    "HIGHEST_EST" -> "Sort: Highest $"
                                    else -> "Sort: Newest"
                                }
                                AssistChip(
                                    onClick = { repairsSortMode = nextSort },
                                    label = { Text(sortLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    leadingIcon = {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    modifier = Modifier.testTag("repairs_sort_cycle_chip")
                                )
                            }
                            items(listOf("ALL" to "Any Priority", "Urgent" to "Urgent", "High" to "High")) { (pKey, pLabel) ->
                                FilterChip(
                                    selected = repairsPriorityFilter == pKey,
                                    onClick = { repairsPriorityFilter = pKey },
                                    label = { Text(pLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.testTag("repairs_priority_${pKey.lowercase(java.util.Locale.US)}")
                                )
                            }
                        }

                        // Technician Dispatch Workload Filter Row
                        if (techWorkloadList.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("repairs_tech_filter_row")
                            ) {
                                item {
                                    FilterChip(
                                        selected = repairsTechFilter == "ALL",
                                        onClick = { repairsTechFilter = "ALL" },
                                        label = { Text("All Techs", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                                items(techWorkloadList) { (techName, activeCount) ->
                                    val firstName = techName.substringBefore(' ').ifBlank { techName }
                                    FilterChip(
                                        selected = repairsTechFilter.equals(techName, ignoreCase = true),
                                        onClick = {
                                            repairsTechFilter = if (repairsTechFilter.equals(techName, ignoreCase = true)) "ALL" else techName
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp))
                                        },
                                        label = {
                                            Text(
                                                text = if (activeCount > 0) "$firstName ($activeCount)" else firstName,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        // Batch Ready-to-Bill Action Strip when completed photo-verified repairs await invoicing
                        if (hasAdminAccess && readyToBillOrders.isNotEmpty()) {
                            val readySum = readyToBillOrders.sumOf { it.estimate.coerceAtLeast(0.0) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF059669).copy(alpha = 0.12f),
                                border = BorderStroke(1.2.dp, Color(0xFF10B981).copy(alpha = 0.48f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("repairs_ready_to_bill_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Receipt,
                                            contentDescription = null,
                                            tint = Color(0xFF059669),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "${readyToBillOrders.size} Repair${if (readyToBillOrders.size == 1) "" else "s"} Ready to Bill",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF047857)
                                            )
                                            Text(
                                                text = "$${String.format(java.util.Locale.US, "%,.0f", readySum)} photo-verified & ready for invoicing",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { showBillAllReadyConfirm = true },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .testTag("repairs_bill_all_ready_btn")
                                    ) {
                                        Text(
                                            text = if (readyToBillOrders.size == 1) "Bill Now" else "Bill All (${readyToBillOrders.size})",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        // Archive Billed Tickets Action Strip (clears billed work orders into Archived history)
                        if (hasAdminAccess && woSummary.billedCount > 0 && (activeFilter == "ALL" || activeFilter == "BILLED")) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("repairs_archive_billed_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "${woSummary.billedCount} Billed Ticket${if (woSummary.billedCount == 1) "" else "s"} Ready to Archive",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Clears active queue — reports & photos stay saved in Archived",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { showArchiveAllBilledConfirm = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("repairs_archive_all_billed_btn")
                                    ) {
                                        Text(
                                            text = if (woSummary.billedCount == 1) "Archive" else "Archive All (${woSummary.billedCount})",
                                            fontSize = 11.sp,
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

                if (displayedOrders.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Build,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                if (woSummary.totalCount > 0 && (activeFilter != "ALL" || repairsSearchQuery.isNotBlank() || repairsPriorityFilter != "ALL" || repairsTechFilter != "ALL")) {
                                    Text(
                                        text = "No Work Orders Match Current Filters",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "You have ${woSummary.totalCount} total repair work order(s). Reset search and filters to view all.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = {
                                            repairsSearchQuery = ""
                                            repairsPriorityFilter = "ALL"
                                            repairsTechFilter = "ALL"
                                            viewModel.setRepairsStatusFilter("ALL")
                                        },
                                        modifier = Modifier.testTag("repairs_show_all_btn")
                                    ) {
                                        Text("Show All (${woSummary.totalCount})", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text(
                                        text = "No Repair Work Orders Yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Create a repair or filter-clean work order, or tap Sync to pull the latest work orders from Firestore / Admin Website.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { viewModel.syncRepairsNow(notifyUser = true) },
                                        modifier = Modifier.testTag("repairs_empty_sync_btn")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sync Work Orders", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else if (repairsViewMode == "TABLE") {
                    item(key = "repairs_table_container") {
                        RepairWorkOrderTable(
                            orders = displayedOrders,
                            hasAdminAccess = hasAdminAccess,
                            onOpenRepairReport = { wo -> activeRepairForReport = wo },
                            onEditWorkOrder = { wo ->
                                editingWorkOrder = wo
                                showWorkOrderEditDialog = true
                            },
                            onQuickStartWorkOrder = { wo ->
                                viewModel.saveWorkOrder(
                                    wo.copy(
                                        status = "IN_PROGRESS",
                                        lastModified = System.currentTimeMillis()
                                    )
                                )
                            },
                            onBillWorkOrder = { wo ->
                                viewModel.billWorkOrder(wo, onNeedsRepairReport = { activeRepairForReport = wo })
                            },
                            onArchiveWorkOrder = { wo ->
                                viewModel.archiveWorkOrder(wo)
                            },
                            onRestoreWorkOrder = { wo ->
                                viewModel.restoreWorkOrder(wo)
                            }
                        )
                    }
                } else {
                    items(displayedOrders, key = { it.id }) { wo ->
                        val matchedCustomer = remember(wo.customerId, allCustomers) {
                            allCustomers.find { it.id == wo.customerId }
                        }
                        RepairWorkOrderCard(
                            workOrder = wo,
                            hasAdminAccess = hasAdminAccess,
                            onOpenRepairReport = { activeRepairForReport = wo },
                            onEditWorkOrder = {
                                editingWorkOrder = wo
                                showWorkOrderEditDialog = true
                            },
                            onBillWorkOrder = {
                                viewModel.billWorkOrder(wo, onNeedsRepairReport = { activeRepairForReport = wo })
                            },
                            onDeleteWorkOrder = { workOrderPendingDelete = wo },
                            onQuickStartWorkOrder = {
                                viewModel.saveWorkOrder(
                                    wo.copy(
                                        status = "IN_PROGRESS",
                                        lastModified = System.currentTimeMillis()
                                    )
                                )
                            },
                            onArchiveWorkOrder = { viewModel.archiveWorkOrder(wo) },
                            onRestoreWorkOrder = { viewModel.restoreWorkOrder(wo) },
                            onEmailRepairReport = {
                                viewModel.emailRepairServiceReport(
                                    context = repairContext,
                                    workOrder = wo,
                                    onNeedsCredentials = {
                                        Toast.makeText(
                                            repairContext,
                                            "Configure SMTP sender credentials in Settings to send emails directly.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                )
                            },
                            onOpenCustomerProfile = matchedCustomer?.let { cust ->
                                { viewModel.openCustomerProfile(cust) }
                            },
                            customerAddress = matchedCustomer?.address.orEmpty(),
                            customerPhone = matchedCustomer?.phone.orEmpty(),
                            onNavigateClick = matchedCustomer?.address?.takeIf { it.isNotBlank() }?.let { addr ->
                                { IntentSafety.safeOpenMapsQuery(repairContext, addr) }
                            },
                            onCallClick = matchedCustomer?.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                { IntentSafety.safeDialPhone(repairContext, phone) }
                            },
                            onOpenEstimator = {
                                val matchedEquip = allPoolEquipment.find { it.id == wo.equipmentId }
                                viewModel.openIntelligentEstimator(
                                    customer = matchedCustomer,
                                    equipment = matchedEquip,
                                    existingWorkOrder = wo
                                )
                            },
                            jobVariance = remember(wo, allInvoices) {
                                wo.estimateBreakdown?.let {
                                    com.example.util.IntelligentEstimatingEngine.calculateJobProfitabilityVariance(wo, allInvoices)
                                }
                            },
                            onPreviewProposal = wo.estimateBreakdown?.let {
                                { proposalPreviewWorkOrder = wo }
                            },
                            onLogActuals = wo.estimateBreakdown?.let {
                                { actualsWorkOrder = wo }
                            },
                            onConvertToWorkOrder = wo.estimateBreakdown?.let {
                                { viewModel.convertEstimateToWorkOrder(wo) }
                            }
                        )
                    }
                }
                    }
                }
            }
        }

        // ==================== DIALOGS ====================

        proposalPreviewWorkOrder?.let { propWo ->
            val propBreakdown = propWo.estimateBreakdown
            if (propBreakdown != null) {
                val propCustomer = allCustomers.find { it.id == propWo.customerId }
                com.example.ui.components.BrandedProposalPreviewDialog(
                    workOrder = propWo,
                    breakdown = propBreakdown,
                    branding = activeBranding,
                    customerAddress = propCustomer?.address.orEmpty(),
                    canSendEmailDirectly = adminEmailConfig.isConfiguredForDirectSend,
                    onDismiss = { proposalPreviewWorkOrder = null },
                    onEmailProposal = { viewModel.emailBrandedProposal(propWo) }
                )
            }
        }

        actualsWorkOrder?.let { actWo ->
            com.example.ui.components.JobActualProfitabilityDialog(
                workOrder = actWo,
                invoices = allInvoices,
                onDismiss = { actualsWorkOrder = null },
                onSaveActuals = { actParts, actHours, actHourly, actExpenses, actRev, actNotes ->
                    viewModel.recordActualJobProfitability(
                        workOrder = actWo,
                        actualPartsCost = actParts,
                        actualLaborHours = actHours,
                        actualHourlyLaborCost = actHourly,
                        actualAdditionalExpenses = actExpenses,
                        actualBilledRevenue = actRev,
                        actualCostNotes = actNotes
                    )
                    actualsWorkOrder = null
                }
            )
        }

        // Spiced-Up 360° Technician Profile Dialog
        selectedProfileTech?.let { profileTech ->
            val canDeleteProfileTech = !(profileTech.isLead && profileTech.isActive && activeTechnicians.count { it.isLead } <= 1)
            TechnicianProfileDialog(
                technician = profileTech,
                allCustomers = allCustomers,
                allRouteStops = allRouteStops,
                allReports = allReports,
                hasAdminAccess = hasAdminAccess,
                onDismiss = { selectedProfileTech = null },
                onJumpToTechRoute = { techName ->
                    viewModel.setRouteTechFilter(techName)
                    viewModel.navigateTo(NavigationDestination.ROUTE)
                },
                onSelectCustomer = { cust -> viewModel.openCustomerProfile(cust) },
                onEditTechnician = { techToEdit = profileTech },
                onChangePin = { techToChangePin = profileTech },
                onDeleteTechnician = if (canDeleteProfileTech) {
                    { techToDelete = profileTech }
                } else null
            )
        }

        // Assign Technician to Entire Route Weekday Dialog
        if (showAssignRouteTechDialog) {
            AlertDialog(
                onDismissRequest = { showAssignRouteTechDialog = false },
                title = { Text("Assign Technician to $selectedDay Route", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "Select a technician to assign to all stops on the $selectedDay route:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyColumn(modifier = Modifier.height(220.dp)) {
                            items(activeTechnicians) { tech ->
                                Surface(
                                    onClick = {
                                        viewModel.assignTechnicianToRoute(selectedDay, tech.name)
                                        routeNeedsTechNotify = true
                                        showAssignRouteTechDialog = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (tech.name == currentRouteTech) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(tech.name, fontWeight = FontWeight.Bold)
                                            Text("${tech.truckNumber} • ${tech.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (tech.name == currentRouteTech) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAssignRouteTechDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }

        // Notify Assigned Technician (Push Alert / Zero-Permission SMS) Dialog
        if (showNotifyRouteTechDialog) {
            val assignedTechObj = allTechnicians.find {
                WeeklyProgressCalculator.matchesTechnician(it.name, currentRouteTech)
            }
            NotifyTechnicianRouteDialog(
                selectedDay = selectedDay,
                technicianName = currentRouteTech,
                technician = assignedTechObj,
                stops = customersForSelectedDay,
                companyName = adminStripeConfig?.companyName.orEmpty().ifBlank { "Rainbow Pools" },
                availableTechnicians = activeTechnicians,
                onDismiss = { showNotifyRouteTechDialog = false },
                onSendPush = { targetTechName, stopCount, msg, customNote ->
                    viewModel.notifyTechnicianRouteUpdated(
                        dayOfWeek = selectedDay,
                        technicianName = targetTechName,
                        stopCount = stopCount,
                        message = msg,
                        customNote = customNote,
                        sendPush = true,
                        channelLabel = "Push alert"
                    )
                    routeNeedsTechNotify = false
                },
                onSmsLaunched = { targetTechName, stopCount, msg, customNote ->
                    viewModel.notifyTechnicianRouteUpdated(
                        dayOfWeek = selectedDay,
                        technicianName = targetTechName,
                        stopCount = stopCount,
                        message = msg,
                        customNote = customNote,
                        sendPush = false,
                        channelLabel = "SMS"
                    )
                    routeNeedsTechNotify = false
                }
            )
        }

        // Reassign Customer Technician or Service Day Dialog
        customerToReassign?.let { target ->
            val currentTechName = target.assignedTechnician.ifBlank { "Robert Offenbacker" }
            AlertDialog(
                onDismissRequest = { customerToReassign = null },
                title = {
                    Text(
                        text = "Reassign ${target.name}",
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Assigned Technician",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            activeTechnicians.forEach { tech ->
                                val isAssignedTech = tech.name.equals(currentTechName, ignoreCase = true)
                                FilterChip(
                                    selected = isAssignedTech,
                                    onClick = {
                                        viewModel.assignTechnicianToCustomer(target.id, tech.name)
                                        routeNeedsTechNotify = true
                                        customerToReassign = target.copy(assignedTechnician = tech.name)
                                    },
                                    label = {
                                        Text(
                                            text = tech.name,
                                            fontWeight = if (isAssignedTech) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = if (isAssignedTech) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }

                        HorizontalDivider()

                        Text(
                            text = "Service Route Weekday",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            DAYS_OF_WEEK.forEach { day ->
                                val isCurrent = day.equals(target.serviceDayOfWeek, ignoreCase = true)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            viewModel.reassignCustomerDay(target.id, day)
                                            routeNeedsTechNotify = true
                                            customerToReassign = null
                                        }
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = day,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isCurrent) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { customerToReassign = null }) {
                        Text("Done")
                    }
                }
            )
        }

        // Add Stop to Selected Day Dialog
        if (showAssignCustomerDialog) {
            val otherDayCustomers = allCustomers.filter {
                val d = it.serviceDayOfWeek.trim()
                val s = selectedDay.trim()
                !(d.equals(s, ignoreCase = true) || d.startsWith(s.take(3), ignoreCase = true)) && it.isActive
            }

            AlertDialog(
                onDismissRequest = { showAssignCustomerDialog = false },
                title = { Text("Add Pool Account to $selectedDay", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "Select an existing account to move to $selectedDay:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (otherDayCustomers.isEmpty()) {
                            Text("All active accounts are already assigned to $selectedDay.")
                        } else {
                            LazyColumn(modifier = Modifier.height(260.dp)) {
                                items(otherDayCustomers) { cust ->
                                    Surface(
                                        onClick = {
                                            viewModel.reassignCustomerDay(cust.id, selectedDay)
                                            showAssignCustomerDialog = false
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cust.name, fontWeight = FontWeight.Bold)
                                                Text("Current: ${cust.serviceDayOfWeek} • ${cust.address}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAssignCustomerDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }

        // Add Technician Dialog
        if (showAddTechDialog) {
            TechnicianEditDialog(
                technician = null,
                title = "Add Field Technician",
                onDismiss = { showAddTechDialog = false },
                onSave = { newTech ->
                    viewModel.saveTechnician(newTech)
                    showAddTechDialog = false
                }
            )
        }

        // Edit Technician Dialog
        if (techToEdit != null) {
            TechnicianEditDialog(
                technician = techToEdit,
                title = "Edit Technician Details",
                onDismiss = { techToEdit = null },
                onSave = { updatedTech ->
                    viewModel.saveTechnician(updatedTech)
                    techToEdit = null
                }
            )
        }

        // SMS Alerts Dialog for Technicians (Single or Broadcast)
        if (smsTechTarget != null || showTechBulkSmsDialog) {
            val targetTech = smsTechTarget
            SmsAlertComposerDialog(
                initialRecipientName = targetTech?.name.orEmpty(),
                initialRecipientPhone = targetTech?.phone.orEmpty(),
                initialAudience = "tech",
                initialDayOfWeek = selectedDay,
                companyName = adminStripeConfig?.companyName.orEmpty().ifBlank { "Rainbow Pools" },
                customers = allCustomers,
                technicians = activeTechnicians,
                allowBulkModes = true,
                onDismiss = {
                    smsTechTarget = null
                    showTechBulkSmsDialog = false
                }
            )
        }

        // Change PIN Dialog
        techToChangePin?.let { targetTech ->
            var newPin by remember(targetTech.id) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { techToChangePin = null },
                title = { Text("Change PIN for ${targetTech.name}", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Enter a new 4-digit numeric login PIN:")
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) newPin = it },
                            label = { Text("New 4-Digit PIN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("change_pin_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.saveTechnician(targetTech.copy(pin = newPin))
                            techToChangePin = null
                        },
                        enabled = newPin.length == 4,
                        modifier = Modifier.testTag("save_change_pin_button")
                    ) {
                        Text("Save PIN")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { techToChangePin = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Delete Technician Confirmation Dialog
        techToDelete?.let { targetTech ->
            val activeLeads = activeTechnicians.count { it.isLead }
            val isSoleActiveLead = targetTech.isLead && targetTech.isActive && activeLeads <= 1
            val assignedPoolCount = allCustomers.count {
                it.isActive && it.assignedTechnician.trim().equals(targetTech.name.trim(), ignoreCase = true)
            }
            AlertDialog(
                onDismissRequest = { techToDelete = null },
                title = { Text("Delete Technician", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        if (isSoleActiveLead) {
                            "${targetTech.name} is the only active Lead/Admin technician. Assign another active Lead/Admin first before deleting."
                        } else if (assignedPoolCount > 0) {
                            "Are you sure you want to remove ${targetTech.name} (${targetTech.truckNumber.ifBlank { "Fleet Truck" }}) from the field team? Their $assignedPoolCount assigned pool account${if (assignedPoolCount == 1) "" else "s"} will be unassigned from their route."
                        } else {
                            "Are you sure you want to remove ${targetTech.name} (${targetTech.truckNumber.ifBlank { "Fleet Truck" }}) from the field team?"
                        }
                    )
                },
                confirmButton = {
                    if (!isSoleActiveLead) {
                        Button(
                            onClick = {
                                viewModel.deleteTechnician(targetTech)
                                techToDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("confirm_delete_tech_btn")
                        ) {
                            Text("Delete")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { techToDelete = null }) {
                        Text(if (isSoleActiveLead) "OK" else "Cancel")
                    }
                }
            )
        }

        // Create / Edit Repair Work Order Dialog
        if (showWorkOrderEditDialog) {
            WorkOrderEditDialog(
                initial = editingWorkOrder,
                customers = allCustomers,
                technicians = activeTechnicians,
                onDismiss = {
                    showWorkOrderEditDialog = false
                    editingWorkOrder = null
                },
                onSave = { updated ->
                    viewModel.saveWorkOrder(updated) { ok ->
                        if (ok) {
                            showWorkOrderEditDialog = false
                            editingWorkOrder = null
                        }
                    }
                },
                onDelete = editingWorkOrder?.let { targetWo ->
                    {
                        showWorkOrderEditDialog = false
                        editingWorkOrder = null
                        workOrderPendingDelete = targetWo
                    }
                }
            )
        }

        // Dedicated Assigned Repair Service Report Dialog (Requires Work Performed + Photos to Complete)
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
                        context = repairContext,
                        workOrder = updatedWo,
                        onNeedsCredentials = {
                            Toast.makeText(
                                repairContext,
                                "Configure SMTP sender credentials in Settings to send emails directly.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                }
            )
        }

        // Safe Delete Confirmation Dialog for Repair Work Orders
        workOrderPendingDelete?.let { woToDelete ->
            AlertDialog(
                onDismissRequest = { workOrderPendingDelete = null },
                title = { Text("Delete Work Order?", fontWeight = FontWeight.ExtraBold) },
                text = {
                    Text(
                        "Permanently remove ${woToDelete.category} for ${woToDelete.customerName}? This also removes its attached repair report.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteWorkOrder(woToDelete.id)
                            workOrderPendingDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { workOrderPendingDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Batch Bill All Ready Completed Repairs Confirmation Dialog
        if (showBillAllReadyConfirm) {
            val readyOrders = repairsUiState.allOrders.filter {
                it.status.equals("COMPLETED", ignoreCase = true) && it.isRepairReportCompleteReady()
            }
            val totalAmt = readyOrders.sumOf { it.estimate.coerceAtLeast(0.0) }
            AlertDialog(
                onDismissRequest = { showBillAllReadyConfirm = false },
                title = { Text("Bill ${readyOrders.size} Completed Repair${if (readyOrders.size == 1) "" else "s"}?", fontWeight = FontWeight.ExtraBold) },
                text = {
                    Text(
                        "Create invoices totaling $${String.format(java.util.Locale.US, "%,.2f", totalAmt)} for ${readyOrders.size} photo-verified completed repair(s) and mark them as BILLED?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            readyOrders.forEach { wo ->
                                viewModel.billWorkOrder(wo)
                            }
                            showBillAllReadyConfirm = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                    ) {
                        Text("Bill All (${readyOrders.size})", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBillAllReadyConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Batch Archive All Billed Repairs Confirmation Dialog
        if (showArchiveAllBilledConfirm) {
            val billedCount = repairsUiState.summary.billedCount
            AlertDialog(
                onDismissRequest = { showArchiveAllBilledConfirm = false },
                title = { Text("Archive $billedCount Billed Ticket${if (billedCount == 1) "" else "s"}?", fontWeight = FontWeight.ExtraBold) },
                text = {
                    Text(
                        "Move $billedCount billed work order(s) out of your active table and into the Archived tab? All repair reports, photos, and invoices stay permanently saved.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.archiveAllBilledWorkOrders()
                            showArchiveAllBilledConfirm = false
                        }
                    ) {
                        Text("Archive ($billedCount)", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showArchiveAllBilledConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun AdminCommandTopBar(
    section: AdminMenuSection,
    adminName: String,
    onBackClick: () -> Unit,
    onOpenMenuClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onExitToFieldApp: () -> Unit
) {
    Surface(
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_command_top_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = com.example.ui.theme.resolveCardHeroGradientColors(
                            com.example.ui.theme.LocalAppThemeMode.current,
                            com.example.ui.theme.LocalIsDarkTheme.current
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(52.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("admin_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (section == AdminMenuSection.MENU) "Back to Field App" else "Back to Admin Menu",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, lineHeight = 18.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (section == AdminMenuSection.MENU) {
                                "Admin Command • ${adminName.split(" ").firstOrNull() ?: adminName}"
                            } else {
                                section.subtitle
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                            color = Color(0xFFBAE6FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (section != AdminMenuSection.MENU) {
                        Surface(
                            onClick = onOpenMenuClick,
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x28FFFFFF),
                            border = BorderStroke(1.dp, Color(0x557DD3FC)),
                            modifier = Modifier.testTag("admin_open_menu_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GridView,
                                    contentDescription = "Admin Menu",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Menu",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = onExitToFieldApp,
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x28FFFFFF),
                            border = BorderStroke(1.dp, Color(0x557DD3FC)),
                            modifier = Modifier.testTag("admin_exit_to_field_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = "Field App",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Field App",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenSettingsClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("admin_top_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminBottomNavigationBar(
    activeSection: AdminMenuSection,
    activeRepairCount: Int,
    onSelectSection: (AdminMenuSection) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_bottom_nav_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(70.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactAdminNavItem(
                    selected = activeSection == AdminMenuSection.MENU,
                    onClick = { onSelectSection(AdminMenuSection.MENU) },
                    icon = if (activeSection == AdminMenuSection.MENU) Icons.Filled.GridView else Icons.Outlined.GridView,
                    contentDescription = "Menu",
                    label = "Menu",
                    modifier = Modifier.weight(1f).testTag("admin_tab_menu")
                )
                CompactAdminNavItem(
                    selected = activeSection == AdminMenuSection.ROUTES,
                    onClick = { onSelectSection(AdminMenuSection.ROUTES) },
                    icon = if (activeSection == AdminMenuSection.ROUTES) Icons.Filled.DirectionsCar else Icons.Outlined.DirectionsCar,
                    contentDescription = "Routes",
                    label = "Routes",
                    modifier = Modifier.weight(1f).testTag("admin_tab_routes")
                )
                CompactAdminNavItem(
                    selected = activeSection == AdminMenuSection.TECHS,
                    onClick = { onSelectSection(AdminMenuSection.TECHS) },
                    icon = if (activeSection == AdminMenuSection.TECHS) Icons.Filled.Person else Icons.Outlined.Person,
                    contentDescription = "Techs",
                    label = "Techs",
                    modifier = Modifier.weight(1f).testTag("admin_tab_techs")
                )
                CompactAdminNavItem(
                    selected = activeSection == AdminMenuSection.CHEM_LOGS,
                    onClick = { onSelectSection(AdminMenuSection.CHEM_LOGS) },
                    icon = if (activeSection == AdminMenuSection.CHEM_LOGS) Icons.Filled.WaterDrop else Icons.Outlined.WaterDrop,
                    contentDescription = "Chem Logs",
                    label = "Chem Logs",
                    modifier = Modifier.weight(1f).testTag("admin_tab_chem_logs")
                )
                CompactAdminNavItem(
                    selected = activeSection == AdminMenuSection.REPAIRS,
                    onClick = { onSelectSection(AdminMenuSection.REPAIRS) },
                    icon = if (activeSection == AdminMenuSection.REPAIRS) Icons.Filled.Build else Icons.Outlined.Build,
                    contentDescription = "Repairs",
                    label = if (activeRepairCount > 0) "Repairs ($activeRepairCount)" else "Repairs",
                    modifier = Modifier.weight(1f).testTag("admin_tab_repairs")
                )
            }
        }
    }
}

@Composable
private fun CompactAdminNavItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val activeTint = MaterialTheme.colorScheme.primary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant
    val pillColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f) else Color.Transparent
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(pillColor)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) activeTint else inactiveTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            letterSpacing = 0.15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeTint else inactiveTint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminMenuGridCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        shadowElevation = 0.5.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = accentColor.copy(alpha = 0.13f),
                    border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.25f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteStopAdminCard(
    customer: Customer,
    stopNumber: Int,
    isFirst: Boolean,
    isLast: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onReassignDay: () -> Unit,
    onCardClick: () -> Unit = {},
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onMeasuredHeightPx: (Int) -> Unit = {},
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val visualTheme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons, isDark, themeMode) {
        getCustomerVisualTheme(customer, isDark, themeMode)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 12f else 0f)
            .onSizeChanged { onMeasuredHeightPx(it.height) }
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isDragging) 2.5.dp else 2.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary else visualTheme.borderColor.copy(alpha = if (isDark) 0.85f else 0.88f)
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 10.dp else 5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(visualTheme.cardTint, MaterialTheme.colorScheme.surface)
                    )
                )
        ) {
            // Crisp Themed Top Accent Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(visualTheme.gradient)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Dedicated Drag Handle (48dp minimum touch target)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .pointerInput(customer.id, isFirst, isLast) {
                            detectVerticalDragGestures(
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragCancel,
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    onDragDelta(dragAmount)
                                }
                            )
                        }
                        .testTag("route_stop_drag_handle_${customer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "Drag to reorder stop",
                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Surface(
                    color = visualTheme.primaryColor,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, visualTheme.accentStripe.copy(alpha = 0.9f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "#$stopNumber",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onCardClick() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "View Profile",
                            tint = visualTheme.onContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = customer.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = visualTheme.lightContainer,
                            border = BorderStroke(1.dp, visualTheme.borderColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${customer.poolType} • ${"%,d".format(customer.poolGallons)} gal",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = visualTheme.onContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = customer.assignedTechnician.ifBlank { "Robert Offenbacker" }.split(" ").firstOrNull() ?: "Tech",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onMoveUp,
                        enabled = !isFirst
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = if (!isFirst) visualTheme.onContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onMoveDown,
                        enabled = !isLast
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = if (!isLast) visualTheme.onContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onReassignDay
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Reassign Tech or Day",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TechnicianAdminCard(
    technician: Technician,
    allCustomers: List<Customer> = emptyList(),
    allRouteStops: List<RouteStop> = emptyList(),
    allReports: List<ServiceReport> = emptyList(),
    canDelete: Boolean = true,
    onOpenProfile: () -> Unit = {},
    onOpenTechRoute: () -> Unit = {},
    onSendSms: () -> Unit = {},
    onEdit: () -> Unit,
    onChangePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val palette = getTechnicianVisualPalette(technician, isDark, themeMode)
    val initials = getTechnicianInitials(technician.name)

    val assignedPools = remember(allCustomers, technician.name) {
        allCustomers.filter {
            it.isActive && it.assignedTechnician.trim().equals(technician.name.trim(), ignoreCase = true)
        }
    }
    val checkedOffCount = remember(assignedPools, allRouteStops, allReports) {
        assignedPools.count { cust ->
            WeeklyProgressCalculator.evaluateStopCompletion(
                customer = cust,
                dayOfWeek = cust.serviceDayOfWeek,
                allRouteStops = allRouteStops,
                allReports = allReports
            ).isCheckedOff
        }
    }
    val progressFraction = if (assignedPools.isNotEmpty()) {
        (checkedOffCount.toFloat() / assignedPools.size.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val managedRevenue = assignedPools.sumOf { it.monthlyRate }
    val daysSummary = remember(technician.assignedDays) {
        technician.assignedDays
            .split(",")
            .map { it.trim().take(3) }
            .filter { it.isNotBlank() }
            .joinToString("/")
    }
    val subtitleText = buildString {
        append(technician.truckNumber.ifBlank { "Truck" })
        append(" • ${assignedPools.size} ")
        append(if (assignedPools.size == 1) "pool" else "pools")
        if (managedRevenue > 0.0) append(" • $${managedRevenue.toInt()}/mo")
        if (daysSummary.isNotBlank()) append(" • $daysSummary")
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenProfile() }
            .testTag("admin_tech_card_${technician.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(palette.primary)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.primary.copy(alpha = if (isDark) 0.24f else 0.14f),
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (technician.isLead) Color(0xFFF5BD02) else palette.primary.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = if (isDark) Color.White else palette.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(9.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = technician.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (technician.isLead) {
                                Surface(
                                    color = Color(0xFFF5BD02),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "ADMIN",
                                        fontSize = 8.5.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF0B2562),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (!technician.isActive) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "INACTIVE",
                                        fontSize = 8.5.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Evenly spaced full-width action row so long technician names never get cramped
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onSendSms,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("sms_tech_button_${technician.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = "Text Technician",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Text", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onOpenTechRoute,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = "Open Route",
                            modifier = Modifier.size(15.dp),
                            tint = palette.primary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Route", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onChangePin,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("change_pin_button_${technician.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Change PIN",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("PIN", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .width(42.dp)
                            .height(36.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Technician",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canDelete) {
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .width(42.dp)
                                .height(36.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("admin_tech_delete_btn_${technician.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Technician",
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFFEF4444)
                            )
                        }
                    }
                }

                if (assignedPools.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 45.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = Color(0xFF10B981),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Text(
                            text = "$checkedOffCount/${assignedPools.size} ✓",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }
            }
        }
    }
}

private data class UnifiedChemLogEntry(
    val id: String,
    val customerId: String,
    val customerName: String,
    val timestamp: Long,
    val technicianName: String,
    val sourceLabel: String,
    val ph: Double,
    val freeChlorine: Double,
    val totalAlkalinity: Int,
    val calciumHardness: Int?,
    val cya: Int?,
    val saltPpm: Int?,
    val statusLabel: String,
    val isBalanced: Boolean,
    val notes: String
)

@Composable
private fun AdminChemLogsSpaceSection(
    allCustomers: List<Customer>,
    allWaterReadings: List<WaterChemistryReadingEntity>,
    allReports: List<ServiceReport>,
    selectedCustomerId: String,
    onSelectCustomerId: (String) -> Unit,
    onLogWaterChemistry: (Customer?) -> Unit,
    onOpenCustomerProfile: (Customer) -> Unit,
    historyWindowDays: Int = com.example.util.DatabaseScalingHelper.DEFAULT_HISTORY_WINDOW_DAYS,
    totalReportCount: Int = allReports.size,
    onSetHistoryWindowDays: (Int) -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }

    val unifiedEntries = remember(allWaterReadings, allReports) {
        val fromWaterLab = allWaterReadings.map { r ->
            val balanced = r.ph in 7.2..7.8 && r.freeChlorine in 1.5..5.5 && r.totalAlkalinity in 80..120
            UnifiedChemLogEntry(
                id = "wc_${r.id}",
                customerId = r.customerId,
                customerName = r.customerName.ifBlank { "Pool Account" },
                timestamp = r.createdAtMillis,
                technicianName = r.technicianName.ifBlank { "Field Tech" },
                sourceLabel = "Water Lab Log",
                ph = r.ph,
                freeChlorine = r.freeChlorine,
                totalAlkalinity = r.totalAlkalinity,
                calciumHardness = null,
                cya = null,
                saltPpm = null,
                statusLabel = r.statusSummary.ifBlank { if (balanced) "Sparkling Balanced" else "Needs Dosing" },
                isBalanced = balanced,
                notes = r.notes
            )
        }
        val fromServiceReports = allReports.map { rep ->
            val lsi = computePoolLsiSnapshot(rep)
            val balanced = lsi?.isBalanced ?: (rep.pH in 7.2..7.8 && rep.freeChlorine in 1.5..5.5)
            val dosedSummary = buildList {
                if (rep.liquidChlorineOz > 0) add("${rep.liquidChlorineOz.toInt()} oz Cl")
                if (rep.muriaticAcidOz > 0) add("${rep.muriaticAcidOz.toInt()} oz Acid")
                if (rep.trichlorTabsCount > 0) add("${rep.trichlorTabsCount} Tabs")
                if (rep.shockLbs > 0) add("${rep.shockLbs} lb Shock")
                if (rep.bakingSodaLbs > 0) add("${rep.bakingSodaLbs} lb Bicarb")
                if (rep.saltLbs > 0) add("${rep.saltLbs.toInt()} lb Salt")
            }.joinToString(" • ")
            UnifiedChemLogEntry(
                id = "sr_${rep.id}",
                customerId = rep.customerId,
                customerName = rep.customerName.ifBlank { "Pool Account" },
                timestamp = rep.serviceTimestamp,
                technicianName = rep.technicianName.ifBlank { "Field Tech" },
                sourceLabel = "Service Report",
                ph = rep.pH,
                freeChlorine = rep.freeChlorine,
                totalAlkalinity = rep.totalAlkalinity,
                calciumHardness = rep.calciumHardness,
                cya = rep.cyanuricAcid,
                saltPpm = if (rep.saltPpm > 0) rep.saltPpm else null,
                statusLabel = lsi?.statusLabel ?: if (balanced) "Sparkling Balanced" else "Needs Dosing",
                isBalanced = balanced,
                notes = if (dosedSummary.isNotBlank() && rep.technicianNotes.isNotBlank()) {
                    "Dosed: $dosedSummary — ${rep.technicianNotes}"
                } else {
                    dosedSummary.ifBlank { rep.technicianNotes }
                }
            )
        }
        (fromWaterLab + fromServiceReports).sortedByDescending { it.timestamp }
    }

    val filteredEntries = remember(unifiedEntries, selectedCustomerId) {
        if (selectedCustomerId == "ALL") unifiedEntries
        else unifiedEntries.filter { it.customerId == selectedCustomerId }
    }
    val balancedCount = filteredEntries.count { it.isBalanced }
    val attentionCount = (filteredEntries.size - balancedCount).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_chem_logs_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Executive Chem Logs Banner
        Card(
            shape = RoundedCornerShape(18.dp),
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
                                isDark
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ADMIN WATER CHEMISTRY LOGS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF7DD3FC),
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Fleet Chem Logs & LSI Audit",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Via Service Visits",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE0F2FE),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${filteredEntries.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White)
                                Text("Total Logs", fontSize = 10.sp, color = Color(0xFFBAE6FD))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.22f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$balancedCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color(0xFF6EE7B7))
                                Text("Balanced", fontSize = 10.sp, color = Color(0xFFD1FAE5))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.22f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$attentionCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color(0xFFFDE68A))
                                Text("Needs Dosing", fontSize = 10.sp, color = Color(0xFFFEF3C7))
                            }
                        }
                    }
                }
            }
        }

        // Pool Account Filter Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (historyWindowDays > 0 && totalReportCount > allReports.size) {
                item(key = "chem_archive_expand") {
                    FilterChip(
                        selected = false,
                        onClick = { onSetHistoryWindowDays(com.example.util.DatabaseScalingHelper.ALL_TIME_HISTORY_WINDOW_DAYS) },
                        label = {
                            Text(
                                text = "90d • Load All ($totalReportCount)",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("chem_logs_load_archive_chip")
                    )
                }
            } else if (historyWindowDays == 0 && totalReportCount > 25) {
                item(key = "chem_archive_collapse") {
                    FilterChip(
                        selected = true,
                        onClick = { onSetHistoryWindowDays(com.example.util.DatabaseScalingHelper.DEFAULT_HISTORY_WINDOW_DAYS) },
                        label = {
                            Text(
                                text = "All History • 90d",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("chem_logs_window_90d_chip")
                    )
                }
            }
            item {
                FilterChip(
                    selected = selectedCustomerId == "ALL",
                    onClick = { onSelectCustomerId("ALL") },
                    label = { Text("All Pools (${unifiedEntries.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                )
            }
            items(allCustomers.filter { it.isActive }.take(20), key = { it.id }) { cust ->
                FilterChip(
                    selected = selectedCustomerId == cust.id,
                    onClick = { onSelectCustomerId(cust.id) },
                    label = { Text(cust.name, fontSize = 12.sp, maxLines = 1) }
                )
            }
        }

        if (filteredEntries.isEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No Water Chemistry Logs Yet", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Chemical logs are automatically recorded whenever a Service Report is submitted during a regular service visit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            filteredEntries.take(25).forEach { entry ->
                val matchedCustomer = allCustomers.firstOrNull { it.id == entry.customerId }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (entry.isBalanced) Color(0xFF10B981).copy(alpha = 0.35f) else Color(0xFFF59E0B).copy(alpha = 0.45f)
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
                                Text(
                                    text = entry.customerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${dateFormat.format(Date(entry.timestamp))} • ${entry.technicianName} • ${entry.sourceLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (entry.isBalanced) Color(0xFF10B981).copy(alpha = 0.16f) else Color(0xFFF59E0B).copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = entry.statusLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (entry.isBalanced) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChemMetricPill("Free Cl", "${"%.1f".format(Locale.US, entry.freeChlorine)} ppm", Modifier.weight(1f))
                            ChemMetricPill("pH", "${"%.2f".format(Locale.US, entry.ph)}", Modifier.weight(1f))
                            ChemMetricPill("Alk", "${entry.totalAlkalinity} ppm", Modifier.weight(1f))
                            if (entry.cya != null) {
                                ChemMetricPill("CYA", "${entry.cya} ppm", Modifier.weight(1f))
                            }
                        }

                        if (entry.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = entry.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (matchedCustomer != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { onOpenCustomerProfile(matchedCustomer) }) {
                                    Text("Client Profile", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChemMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechnicianEditDialog(
    technician: Technician?,
    title: String,
    onDismiss: () -> Unit,
    onSave: (Technician) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isExistingTech = technician != null
    val hasExistingPin = technician != null && technician.pin.isNotBlank()
    val isExistingPinHashed = technician != null && com.example.util.CredentialHasher.isHashed(technician.pin)

    var name by remember(technician?.id) { mutableStateOf(technician?.name ?: "") }
    var pin by remember(technician?.id) {
        mutableStateOf(
            when {
                technician == null -> "1234"
                isExistingPinHashed -> ""
                technician.pin.length == 4 && technician.pin.all { it.isDigit() } -> technician.pin
                else -> ""
            }
        )
    }
    var phone by remember(technician?.id) { mutableStateOf(technician?.phone ?: "") }
    var email by remember(technician?.id) { mutableStateOf(technician?.email ?: "") }
    var truckNumber by remember(technician?.id) { mutableStateOf(technician?.truckNumber ?: "Truck #1") }
    var assignedDays by remember(technician?.id) { mutableStateOf(technician?.assignedDays ?: "Monday,Wednesday,Friday") }
    var isAdminOrManager by remember(technician?.id) { mutableStateOf(technician?.isLead ?: false) }
    var homeAddress by remember(technician?.id) { mutableStateOf(technician?.homeAddress ?: "") }
    var resolvedStartLat by remember(technician?.id) { mutableStateOf(technician?.startLat?.takeIf { it.isFinite() && it != 0.0 }) }
    var resolvedStartLon by remember(technician?.id) { mutableStateOf(technician?.startLon?.takeIf { it.isFinite() && it != 0.0 }) }
    var isGeocoding by remember(technician?.id) { mutableStateOf(false) }
    var geocodeStatus by remember(technician?.id) { mutableStateOf<String?>(null) }

    val pinIsValid = if (hasExistingPin) {
        pin.isEmpty() || pin.length == 4
    } else {
        pin.length == 4
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Technician Full Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tech_name_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin = it },
                        label = {
                            Text(
                                if (isExistingTech && hasExistingPin) {
                                    "New 4-Digit PIN (blank = keep current)"
                                } else {
                                    "4-Digit Mobile Login PIN *"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                if (isExistingTech && hasExistingPin) {
                                    "Secured •••• (optional)"
                                } else {
                                    "e.g. 1234"
                                }
                            )
                        },
                        supportingText = if (pin.isNotEmpty() && pin.length < 4) {
                            { Text("Enter all 4 digits or clear to keep the current PIN") }
                        } else null,
                        isError = pin.isNotEmpty() && pin.length < 4,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tech_pin_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = truckNumber,
                        onValueChange = { truckNumber = it },
                        label = { Text("Assigned Vehicle / Truck #") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Mobile Phone") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Address") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = assignedDays,
                        onValueChange = { assignedDays = it },
                        label = { Text("Assigned Routes (e.g. Monday,Wednesday)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isAdminOrManager) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (isAdminOrManager) "Admin / Manager (Full Access)" else "Regular Cleaning Technician",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isAdminOrManager) {
                                        "Full access to all customers, billing, analytics & website admin data."
                                    } else {
                                        "Field access only: own daily route stops, assigned repairs, chemicals & reports."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isAdminOrManager,
                                onCheckedChange = { isAdminOrManager = it },
                                modifier = Modifier.testTag("tech_role_admin_manager_switch")
                            )
                        }
                    }
                }
                item {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Home Starting Point (Auto Route Map)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = homeAddress,
                        onValueChange = {
                            homeAddress = it
                            geocodeStatus = null
                        },
                        label = { Text("Home Starting Address") },
                        placeholder = { Text("e.g. 5350 Bogdonoff Dr, Seffner, FL") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tech_home_address_input")
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val query = homeAddress.trim()
                                if (query.isBlank() || isGeocoding) return@FilledTonalButton
                                isGeocoding = true
                                geocodeStatus = "Locating address..."
                                scope.launch {
                                    val resolved = geocodeAddressSafe(context, query)
                                    isGeocoding = false
                                    if (resolved != null) {
                                        resolvedStartLat = resolved.first
                                        resolvedStartLon = resolved.second
                                        geocodeStatus = "Home address verified for route mapping"
                                    } else {
                                        geocodeStatus = "Address saved. Route pin updates automatically when online."
                                    }
                                }
                            },
                            enabled = homeAddress.isNotBlank() && !isGeocoding,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tech_locate_start_btn")
                        ) {
                            if (isGeocoding) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Locating...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Verify Address", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                homeAddress = ""
                                resolvedStartLat = null
                                resolvedStartLon = null
                                geocodeStatus = "Reset to HQ Depot default"
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tech_clear_start_btn")
                        ) {
                            Text("Depot Default", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!geocodeStatus.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = geocodeStatus ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedAddress = homeAddress.trim()
                    val resolvedPin = when {
                        pin.length == 4 -> pin
                        else -> technician?.pin?.takeIf { it.isNotBlank() } ?: "1234"
                    }
                    val saveBlock: (Double?, Double?) -> Unit = { lat, lon ->
                        val updated = (technician ?: Technician(
                            id = "tech_${UUID.randomUUID().toString().take(6)}",
                            name = name.trim(),
                            pin = resolvedPin,
                            phone = phone.trim(),
                            email = email.trim(),
                            truckNumber = truckNumber.trim(),
                            assignedDays = assignedDays.trim(),
                            isActive = true,
                            isLead = isAdminOrManager
                        )).copy(
                            name = name.trim(),
                            pin = resolvedPin,
                            phone = phone.trim(),
                            email = email.trim(),
                            truckNumber = truckNumber.trim(),
                            assignedDays = assignedDays.trim(),
                            isLead = isAdminOrManager,
                            homeAddress = trimmedAddress,
                            startLat = lat,
                            startLon = lon
                        )
                        onSave(updated)
                    }
                    val addressChanged = trimmedAddress.lowercase(Locale.US) != (technician?.homeAddress ?: "").trim().lowercase(Locale.US)
                    if (trimmedAddress.isBlank()) {
                        saveBlock(null, null)
                    } else if (addressChanged || resolvedStartLat == null || resolvedStartLon == null) {
                        scope.launch {
                            isGeocoding = true
                            val resolved = geocodeAddressSafe(context, trimmedAddress)
                            isGeocoding = false
                            saveBlock(resolved?.first ?: resolvedStartLat, resolved?.second ?: resolvedStartLon)
                        }
                    } else {
                        saveBlock(resolvedStartLat, resolvedStartLon)
                    }
                },
                enabled = name.isNotBlank() && pinIsValid && !isGeocoding,
                modifier = Modifier.testTag("save_technician_button")
            ) {
                Text("Save Technician")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private suspend fun geocodeAddressSafe(
    context: android.content.Context,
    address: String
): Pair<Double, Double>? {
    if (address.isBlank()) return null
    val hit = withTimeoutOrNull(6000L) {
        com.example.util.AddressAutocompleteService.geocodeAddress(
            rawAddress = address,
            context = context,
            bypassCache = true
        )
    }
    return hit?.let { it.latitude to it.longitude }
}

@Composable
fun AdminStripeSection(
    viewModel: MainViewModel,
    allCustomers: List<Customer>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val stripeConfig by viewModel.stripeConfig.collectAsState()
    val allInvoices by viewModel.allInvoices.collectAsState()

    var stripeAccountId by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.stripeAccountId ?: "")
    }
    var publishableKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.publishableKey ?: "")
    }
    var secretKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.secretKey ?: "")
    }
    var isLiveMode by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.isLiveMode ?: false)
    }
    var autoInvoice by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.autoInvoicingEnabled ?: true)
    }
    var showSecretKey by remember { mutableStateOf(false) }

    // Quick Payment Link generator state
    var selectedCustomerForPayLink by remember { mutableStateOf(allCustomers.firstOrNull()?.id ?: "") }
    var paymentLinkAmount by remember { mutableStateOf("185.00") }
    var generatedPayLink by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Stripe Executive Header Banner
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF635BFF)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth().testTag("stripe_overview_card")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CreditCard, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Stripe Payments & Invoicing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Rainbow Pools Unlimited LLC Merchant Hub", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isLiveMode) Color(0xFF16A34A) else Color(0xFFF59E0B)
                    ) {
                        Text(
                            text = if (isLiveMode) "LIVE" else "TEST",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Live Billing Ledger Summary
                val collectedTotal = remember(allInvoices) {
                    allInvoices.filter { it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
                }
                val pendingTotal = remember(allInvoices) {
                    allInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
                }
                val stripeConfigured = publishableKey.isNotBlank() && stripeAccountId.isNotBlank()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Collected Revenue", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(String.format(Locale.US, "$%,.2f", collectedTotal), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Outstanding Balance", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(String.format(Locale.US, "$%,.2f", pendingTotal), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (stripeConfigured) {
                        "Connected Account: $stripeAccountId • Auto-Invoicing ${if (autoInvoice) "On" else "Off"}"
                    } else {
                        "Enter your Stripe Account ID & API keys below to enable direct payment links"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Live vs Test Switch & Account Status
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Production Live Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isLiveMode) "Processing real credit cards, debit, & Apple Pay" else "Operating in safe testing sandbox mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isLiveMode,
                        onCheckedChange = { isLiveMode = it }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Monthly Billing Cycle (Once Per Month)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Bill active customers once per calendar month from Billing instead of after every service visit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = autoInvoice,
                        onCheckedChange = { autoInvoice = it }
                    )
                }
            }
        }

        // Stripe API Credentials Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF635BFF), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("API Keys & Merchant Credentials", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = stripeAccountId,
                    onValueChange = { stripeAccountId = it },
                    label = { Text("Stripe Account ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = publishableKey,
                    onValueChange = { publishableKey = it },
                    label = { Text("Publishable Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = secretKey,
                    onValueChange = { secretKey = it },
                    label = { Text("Secret Key") },
                    singleLine = true,
                    visualTransformation = if (showSecretKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecretKey = !showSecretKey }) {
                            Icon(
                                imageVector = if (showSecretKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showSecretKey) "Hide" else "Show"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        viewModel.updateStripeSettings(
                            accountId = stripeAccountId,
                            pubKey = publishableKey,
                            secretKey = secretKey,
                            isLive = isLiveMode,
                            autoInvoice = autoInvoice,
                            biometricLock = stripeConfig?.biometricLockEnabled ?: true
                        )
                        Toast.makeText(context, "Stripe Settings Successfully Saved!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF635BFF)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Stripe Credentials", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Quick Instant Payment Link Generator
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Generate Instant Customer Checkout Link", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))

                if (allCustomers.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(allCustomers) { cust ->
                            val isChosen = selectedCustomerForPayLink == cust.id
                            FilterChip(
                                selected = isChosen,
                                onClick = {
                                    selectedCustomerForPayLink = cust.id
                                    paymentLinkAmount = "%.2f".format(java.util.Locale.US, cust.monthlyRate)
                                },
                                label = {
                                    Text(
                                        text = cust.name.split(" ").firstOrNull() ?: cust.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = paymentLinkAmount,
                        onValueChange = { paymentLinkAmount = it },
                        label = { Text("Amount ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = {
                            val cust = allCustomers.find { it.id == selectedCustomerForPayLink } ?: allCustomers.firstOrNull()
                            val nameSlug = cust?.name?.replace(" ", "-")?.lowercase() ?: "customer"
                            val modeStr = if (isLiveMode) "live" else "test"
                            generatedPayLink = "https://buy.stripe.com/${modeStr}_rp_${nameSlug}_${(paymentLinkAmount.toDoubleOrNull() ?: 185.0).toInt()}"
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Create Link", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }

                if (generatedPayLink != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = generatedPayLink ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(generatedPayLink ?: ""))
                                        Toast.makeText(context, "Payment link copied to clipboard!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        com.example.util.IntentSafety.safeShareText(
                                            context = context,
                                            chooserTitle = "Share Payment Link",
                                            subject = "Rainbow Pools - Service Invoice Payment",
                                            text = "Here is your secure Stripe payment link for pool service: ${generatedPayLink.orEmpty()}"
                                        )
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Invoices & External Dashboard Link
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Customer Invoices (${allInvoices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = {
                            com.example.util.IntentSafety.safeOpenUrl(context, "https://dashboard.stripe.com/dashboard")
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Stripe Portal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (allInvoices.isEmpty()) {
                    Text("No invoices generated yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    allInvoices.take(5).forEach { inv ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        inv.customerName,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        inv.invoiceNumber,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "$${inv.amount.toInt()}",
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (inv.status == "PAID") Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                    ) {
                                        Text(
                                            text = inv.status,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = if (inv.status == "PAID") Color(0xFF15803D) else Color(0xFFB45309),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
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
}

@Composable
private fun RepairKpiTile(
    label: String,
    value: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(if (selected) accent else accent.copy(alpha = 0.45f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
