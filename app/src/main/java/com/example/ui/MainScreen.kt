package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.components.AdminPortalDoorOverlay
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.IntelligentEstimatingEngineDialog
import com.example.ui.components.LiveWeatherRadarDialog
import com.example.ui.components.RemovableGeminiCornerPopup
import com.example.util.LiveWeatherService
import com.example.util.LiveWeatherSnapshot
import com.example.ui.screens.AdminRoutesScreen
import com.example.ui.screens.ChemicalsScreen
import com.example.ui.screens.CustomerManagementScreen
import com.example.ui.screens.CustomerPortalScreen
import com.example.ui.screens.CustomerProfileDialog
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.GeminiAssistantScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.MapsScreen
import com.example.ui.screens.RouteScreen
import com.example.ui.screens.ServiceReportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TechnicianDashboardScreen
import com.example.ui.screens.TechnicianLoginScreen
import com.example.ui.screens.WaterChemistryInputScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.screens.onGoogleSignInClicked
import com.example.ui.screens.signOutFirebase
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.resolveHeaderGradientColors
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onTriggerBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 1. Optional Google Cloud Sync state (No Google Account required to log in or use the app)
    var firebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val authListener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(authListener)
        onDispose {
            Firebase.auth.removeAuthStateListener(authListener)
        }
    }

    val currentUserId = firebaseUser?.uid ?: ""

    // Silently restore previously authorized Google Cloud Sync session on startup/reinstall
    // so live Firestore data immediately reconciles over any stale Android Auto Backup.
    LaunchedEffect(Unit) {
        val isRobolectric = android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (!isRobolectric && Firebase.auth.currentUser == null) {
            runCatching {
                val credentialManager = CredentialManager.create(context)
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        firebaseUser = Firebase.auth.currentUser
                    },
                    onUnauthenticated = { },
                    scope = scope
                )
            }
        }
    }

    // 2. States & ViewModels
    val destination by viewModel.currentDestination.collectAsState()
    val canNavigateBack by viewModel.canNavigateBack.collectAsState()
    val appThemeMode by viewModel.appThemeMode.collectAsState()
    val isAiPopupVisible by viewModel.isAiPopupVisible.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val isTechnicianAuthenticated by viewModel.isTechnicianAuthenticated.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsState()
    val showAdminPortalDoor by viewModel.showAdminPortalDoor.collectAsState()
    val selectedCustomerProfile by viewModel.selectedCustomerProfile.collectAsState()
    val estimatorRequest by viewModel.estimatorRequest.collectAsState()
    val liveWeather by viewModel.liveWeatherState.collectAsState()
    val isRefreshingWeather by viewModel.isRefreshingWeather.collectAsState()
    val weatherError by viewModel.weatherError.collectAsState()
    val selectedDay by viewModel.selectedDay.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showWeatherRadarDialog by remember { mutableStateOf(false) }
    var pendingSyncAfterGoogleSignIn by remember { mutableStateOf(false) }
    var isConnectingGoogle by remember { mutableStateOf(false) }
    var googleConnectError by remember { mutableStateOf<String?>(null) }
    var rootExitArmed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshLiveWeather(force = false)
        while (true) {
            delay(10 * 60 * 1000L)
            viewModel.refreshLiveWeather(force = false)
        }
    }

    LaunchedEffect(destination) {
        rootExitArmed = false
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collectLatest { event ->
            snackbarHostState.showSnackbar(event.message)
        }
    }

    // Biometric Security Lock
    if (isAppLocked) {
        BiometricLockOverlay(
            onTriggerBiometric = onTriggerBiometric,
            onPinEntered = { pin ->
                viewModel.unlockAppWithPin(pin)
            }
        )
        return
    }

    // Secured Technician Login Gating on App Open
    if (!isTechnicianAuthenticated && destination != NavigationDestination.TECH_LOGIN) {
        TechnicianLoginScreen(viewModel = viewModel)
        return
    }

    // Intercept Android hardware/gesture Back so it steps back page-by-page instead of exiting
    BackHandler(enabled = canNavigateBack || !rootExitArmed) {
        if (viewModel.navigateBack()) {
            rootExitArmed = false
        } else {
            rootExitArmed = true
            scope.launch {
                snackbarHostState.showSnackbar("Already on Home Route — press Back again to exit")
            }
            scope.launch {
                delay(2200)
                rootExitArmed = false
            }
        }
    }

    // 3. Global Clickable Customer Profile Modal (Opens when tapping accounts on any screen)
    selectedCustomerProfile?.let { customer ->
        val allVisibleCustomers by viewModel.visibleCustomers.collectAsState()
        val allReports by viewModel.visibleReports.collectAsState()
        val allInvoices by viewModel.allInvoices.collectAsState()
        val allWorkOrders by viewModel.visibleWorkOrders.collectAsState()
        val allTechnicians by viewModel.allTechnicians.collectAsState()
        val allBodiesOfWater by viewModel.allBodiesOfWater.collectAsState()
        val allPoolEquipment by viewModel.allPoolEquipment.collectAsState()
        val biFinancialConfig by viewModel.biFinancialConfig.collectAsState()
        val chemicalInventory by viewModel.chemicalInventory.collectAsState()
        val dayCustomers = remember(allVisibleCustomers, customer.serviceDayOfWeek) {
            allVisibleCustomers.filter {
                it.isActive && it.serviceDayOfWeek.trim().equals(customer.serviceDayOfWeek.trim(), ignoreCase = true)
            }
        }
        val customerReports = remember(allReports, customer.id) {
            allReports.filter { it.customerId == customer.id }
        }
        val customerInvoices = remember(allInvoices, customer.id) {
            allInvoices.filter { it.customerId == customer.id }
        }
        val customerWorkOrders = remember(allWorkOrders, customer.id) {
            allWorkOrders.filter { it.customerId == customer.id }
        }
        val customerBodies = remember(allBodiesOfWater, customer.id) {
            allBodiesOfWater.filter { it.customerId == customer.id }
        }
        val customerEquipment = remember(allPoolEquipment, customer.id) {
            allPoolEquipment.filter { it.customerId == customer.id }
        }
        val activeTechnicians = remember(allTechnicians) { allTechnicians.filter { it.isActive } }
        CustomerProfileDialog(
            customer = customer,
            serviceReports = customerReports,
            technicians = if (hasAdminAccess) activeTechnicians else listOf(currentTech),
            hasAdminAccess = hasAdminAccess,
            dayCustomers = dayCustomers,
            chemicalInventory = chemicalInventory,
            onUpdateMonthlyRate = { newRate ->
                viewModel.updateCustomerMonthlyRate(customer.id, newRate)
            },
            financialConfig = biFinancialConfig,
            onSaveServiceFrequency = { freq ->
                viewModel.updateCustomerServiceFrequency(customer.id, freq)
            },
            customerEquipment = customerEquipment,
            currentTechnicianName = currentTech.name,
            onSaveEquipment = { eq -> viewModel.savePoolEquipment(eq) },
            onDeleteEquipment = { eq -> viewModel.deletePoolEquipment(eq) },
            onScanEquipmentDataPlate = { bmp -> viewModel.scanEquipmentDataPlate(bmp) },
            onCreateWorkOrderForEquipment = { eq, issue ->
                viewModel.createWorkOrderForEquipment(customer, eq, issue)
            },
            onBuildEstimateForEquipment = { eq ->
                viewModel.closeCustomerProfile()
                viewModel.openIntelligentEstimator(customer = customer, equipment = eq)
            },
            customerInvoices = customerInvoices,
            customerWorkOrders = customerWorkOrders,
            bodiesOfWater = customerBodies,
            onSaveBodyOfWater = { body -> viewModel.saveBodyOfWater(body) },
            onDeleteBodyOfWater = { body -> viewModel.deleteBodyOfWater(body) },
            onOpenInvoice = {
                viewModel.closeCustomerProfile()
                viewModel.navigateTo(NavigationDestination.INVOICES)
            },
            onOpenWorkOrder = {
                viewModel.closeCustomerProfile()
                viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES)
            },
            onDismiss = { viewModel.closeCustomerProfile() },
            onStartService = {
                viewModel.closeCustomerProfile()
                viewModel.startServiceForCustomer(customer)
            },
            onEdit = {
                viewModel.closeCustomerProfile()
                viewModel.editCustomerFromProfile(customer)
            },
            onOpenPortal = {
                viewModel.closeCustomerProfile()
                viewModel.navigateTo(NavigationDestination.PORTAL)
            },
            onAssignTechnician = { techName ->
                viewModel.assignTechnicianToCustomer(customer.id, techName)
            },
            onReassignDay = { day ->
                viewModel.reassignCustomerDay(customer.id, day)
            },
            onLogWaterChemistry = {
                viewModel.closeCustomerProfile()
                viewModel.openWaterChemistryForCustomer(customer)
            }
        )
    }

    // 3b. Global Intelligent Estimating Engine Modal (Equipment -> Supplier Pricing -> Inventory -> Proposal -> Signature -> Dispatch -> Invoice -> Actuals)
    estimatorRequest?.let { req ->
        val estCustomers by viewModel.visibleCustomers.collectAsState()
        val estEquipment by viewModel.allPoolEquipment.collectAsState()
        val estInventory by viewModel.chemicalInventory.collectAsState()
        val estTechs by viewModel.allTechnicians.collectAsState()
        val estFinancialConfig by viewModel.biFinancialConfig.collectAsState()
        val estEmailConfig by viewModel.emailConfig.collectAsState()
        val estSettings by viewModel.estimatingSettings.collectAsState()
        val estBranding by viewModel.activeBranding.collectAsState()
        val estInvoices by viewModel.allInvoices.collectAsState()
        IntelligentEstimatingEngineDialog(
            initialCustomer = req.customer,
            initialEquipment = req.equipment,
            existingWorkOrder = req.existingWorkOrder,
            allCustomers = estCustomers,
            allEquipment = estEquipment,
            inventory = estInventory,
            technicians = estTechs.filter { it.isActive },
            defaultTechnicianName = currentTech.name,
            defaultBurdenedHourlyRate = estFinancialConfig.laborBurdenConfig.fullyBurdenedHourlyRate,
            canSendEmailDirectly = estEmailConfig.isConfiguredForDirectSend,
            estimatingSettings = estSettings,
            branding = estBranding,
            invoices = estInvoices,
            onUpdateEstimatingSettings = { viewModel.updateEstimatingSettings(it) },
            onAddCustomSupplierItem = { viewModel.addCustomSupplierCatalogItem(it) },
            onRecordActuals = { wo, actParts, actHours, actHourly, actExpenses, actRev, actNotes ->
                viewModel.recordActualJobProfitability(
                    workOrder = wo,
                    actualPartsCost = actParts,
                    actualLaborHours = actHours,
                    actualHourlyLaborCost = actHourly,
                    actualAdditionalExpenses = actExpenses,
                    actualBilledRevenue = actRev,
                    actualCostNotes = actNotes
                )
            },
            onConvertEstimateToWorkOrder = { wo, schedDate, installer ->
                viewModel.convertEstimateToWorkOrder(wo, schedDate, installer)
            },
            onEmailBrandedProposal = { wo ->
                viewModel.emailBrandedProposal(wo)
            },
            onDismiss = { viewModel.closeIntelligentEstimator() },
            onSaveEstimate = { cust, equip, category, priority, installer, installDate, notes, breakdown, reserveNow, sendEmail, invoiceMode ->
                viewModel.saveIntelligentEstimate(
                    context = context,
                    customer = cust,
                    equipment = equip,
                    existingWorkOrder = req.existingWorkOrder,
                    category = category,
                    priority = priority,
                    assignedInstaller = installer,
                    scheduledInstallDate = installDate,
                    scopeNotes = notes,
                    breakdown = breakdown,
                    reserveEquipmentNow = reserveNow,
                    sendEmailToCustomer = sendEmail,
                    createInvoiceMode = invoiceMode,
                    onComplete = { viewModel.closeIntelligentEstimator() }
                )
            }
        )
    }

    // Optional Google Account & Cloud Sync Dialog
    if (showAccountDialog) {
        val user = firebaseUser
        AlertDialog(
            onDismissRequest = {
                if (!isConnectingGoogle) {
                    showAccountDialog = false
                    pendingSyncAfterGoogleSignIn = false
                    googleConnectError = null
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val brandName = com.example.ui.theme.LocalCompanyBranding.current.companyName.ifBlank { "Rainbow Pools" }
                    Text(
                        text = if (user != null) "$brandName Cloud Account" else "Device Mode & Cloud Sync",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            },
            text = {
                Column {
                    if (user != null) {
                        Text(
                            text = "Signed in with Google:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = user.email ?: "Connected Google Account",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (!user.displayName.isNullOrBlank()) {
                            Text(
                                text = user.displayName ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "Device-Local Mode (No Google Account Required)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (pendingSyncAfterGoogleSignIn) {
                                "Cloud upload requires a Google account so Firebase knows which private business database belongs to you. Connect Google below to start your cloud upload automatically."
                            } else {
                                "Routes, customer accounts, water chemistry, and reports work completely offline and are saved locally on this device. Google Sign-In is optional for multi-device Cloud Sync."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (user != null && syncInfo.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = if (user != null && syncInfo.isOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (user != null) "SQLite + Firebase Status" else "Local SQLite Storage",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = syncInfo.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!googleConnectError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = googleConnectError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (user != null && hasAdminAccess) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = {
                                viewModel.syncCloudNow()
                                showAccountDialog = false
                            },
                            modifier = Modifier.fillMaxWidth().testTag("account_dialog_sync_btn")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Force Cloud Synchronize Now")
                        }
                    }
                }
            },
            confirmButton = {
                if (user != null) {
                    OutlinedButton(
                        onClick = {
                            showAccountDialog = false
                            googleConnectError = null
                            signOutFirebase(context, scope) {
                                firebaseUser = null
                            }
                        },
                        modifier = Modifier.testTag("account_dialog_signout_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Disconnect Google",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Disconnect Google", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Button(
                        enabled = !isConnectingGoogle,
                        onClick = {
                            isConnectingGoogle = true
                            googleConnectError = null
                            val credentialManager = CredentialManager.create(context)
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isConnectingGoogle = false
                                    firebaseUser = Firebase.auth.currentUser
                                    if (pendingSyncAfterGoogleSignIn) {
                                        pendingSyncAfterGoogleSignIn = false
                                        showAccountDialog = false
                                        viewModel.syncCloudNow()
                                    }
                                },
                                onAuthError = { err ->
                                    isConnectingGoogle = false
                                    googleConnectError = err
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isConnectingGoogle = false
                                }
                            )
                        },
                        modifier = Modifier.testTag("account_dialog_google_signin_btn")
                    ) {
                        if (isConnectingGoogle) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connecting...")
                        } else {
                            Text(if (pendingSyncAfterGoogleSignIn) "Connect Google & Upload" else "Connect Google (Optional)")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isConnectingGoogle,
                    onClick = {
                        showAccountDialog = false
                        pendingSyncAfterGoogleSignIn = false
                        googleConnectError = null
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showWeatherRadarDialog) {
        val allCustomers by viewModel.allCustomers.collectAsState()
        val dayStops = remember(allCustomers, selectedDay) {
            allCustomers.filter { it.isActive && it.serviceDayOfWeek.equals(selectedDay, ignoreCase = true) }
                .ifEmpty { allCustomers.filter { it.isActive } }
        }
        LiveWeatherRadarDialog(
            weather = liveWeather,
            isRefreshing = isRefreshingWeather,
            errorMessage = weatherError,
            routeStops = dayStops,
            defaultLat = MainViewModel.DEPOT_LAT,
            defaultLon = MainViewModel.DEPOT_LON,
            defaultLocationLabel = "Seffner / Tampa Bay, FL",
            onRefresh = { viewModel.refreshLiveWeather(force = true) },
            onDismiss = { showWeatherRadarDialog = false }
        )
    }

    val isFullScreenAdmin = destination == NavigationDestination.ADMIN_ROUTES && hasAdminAccess

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = if (isFullScreenAdmin) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            topBar = {
                if (!isFullScreenAdmin) {
                    MainTopAppBar(
                        destination = destination,
                        showBackButton = canNavigateBack && destination != NavigationDestination.ROUTE,
                        onBackClick = { viewModel.navigateBack() },
                        appThemeMode = appThemeMode,
                        onCycleThemeMode = { viewModel.cycleAppThemeMode() },
                        onToggleSunMode = { viewModel.toggleSunMode() },
                        currentTechFirstName = currentTech.name.split(" ").firstOrNull() ?: currentTech.name,
                        hasAdminAccess = hasAdminAccess,
                        syncInfo = syncInfo,
                        isGoogleConnected = firebaseUser != null,
                        liveWeather = liveWeather,
                        onWeatherClick = {
                            if (liveWeather == null) viewModel.refreshLiveWeather(force = true)
                            showWeatherRadarDialog = true
                        },
                        onTechBadgeClick = { viewModel.navigateTo(NavigationDestination.TECH_LOGIN) },
                        onAccountClick = {
                            pendingSyncAfterGoogleSignIn = false
                            googleConnectError = null
                            showAccountDialog = true
                        },
                        onWaterChemistryClick = { viewModel.openWaterChemistryForCustomer() },
                        onChemicalsClick = { viewModel.navigateTo(NavigationDestination.CHEMICALS) },
                        onEstimatingClick = { viewModel.navigateTo(NavigationDestination.INTELLIGENT_ESTIMATING) },
                        onSyncClick = {
                            if (firebaseUser == null) {
                                pendingSyncAfterGoogleSignIn = true
                                googleConnectError = null
                                showAccountDialog = true
                            } else {
                                viewModel.syncCloudNow()
                            }
                        },
                        onSettingsClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) }
                    )
                }
            },
            bottomBar = {
                if (!isTablet && !isFullScreenAdmin) {
                    MainBottomNavBar(
                        destination = destination,
                        hasAdminAccess = hasAdminAccess,
                        onNavigate = { viewModel.navigateTo(it) },
                        onOpenWaterChemistry = { viewModel.openWaterChemistryForCustomer() }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            val showCornerAiPopup = hasAdminAccess && isAiPopupVisible && destination != NavigationDestination.GEMINI_AI && !isFullScreenAdmin
            val cornerBottomOffset = when (destination) {
                NavigationDestination.CUSTOMERS,
                NavigationDestination.CUSTOMER_MANAGEMENT,
                NavigationDestination.ADMIN_ROUTES -> 80.dp
                else -> 14.dp
            }

            if (isTablet) {
                // Adaptive layout for tablets: Side NavigationRail + Main Content
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (!isFullScreenAdmin) {
                        MainSideNavigationRail(
                            destination = destination,
                            hasAdminAccess = hasAdminAccess,
                            onNavigate = { viewModel.navigateTo(it) },
                            onOpenWaterChemistry = { viewModel.openWaterChemistryForCustomer() }
                        )
                        VerticalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            ScreenContent(
                                destination = destination,
                                currentUserId = currentUserId,
                                viewModel = viewModel,
                                hasAdminAccess = hasAdminAccess,
                                onTriggerBiometric = onTriggerBiometric,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        }
                        if (showCornerAiPopup) {
                            CornerAiPopupHost(
                                viewModel = viewModel,
                                onDismissSnackbar = {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Gemini pop-up hidden (re-enable anytime in Settings)")
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 16.dp, bottom = cornerBottomOffset)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ScreenContent(
                            destination = destination,
                            currentUserId = currentUserId,
                            viewModel = viewModel,
                            hasAdminAccess = hasAdminAccess,
                            onTriggerBiometric = onTriggerBiometric,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                    if (showCornerAiPopup) {
                        CornerAiPopupHost(
                            viewModel = viewModel,
                            onDismissSnackbar = {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Gemini pop-up hidden (re-enable anytime in Settings)")
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = cornerBottomOffset)
                        )
                    }
                }
            }
        }

        if (showAdminPortalDoor) {
            AdminPortalDoorOverlay(
                adminName = currentTech.name,
                isAdmin = hasAdminAccess,
                truckNumber = currentTech.truckNumber,
                onDismissFinished = { viewModel.dismissAdminPortalDoor() }
            )
        }
    }
}

@Composable
private fun CornerAiPopupHost(
    viewModel: MainViewModel,
    onDismissSnackbar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aiChatMessages by viewModel.aiChatMessages.collectAsState()
    val isAiThinking by viewModel.isAiThinking.collectAsState()
    val latestAiText = remember(aiChatMessages) {
        aiChatMessages.lastOrNull { it.first == "model" }?.second
            ?: "Ask me about LSI balance, pump priming, or route optimization."
    }
    RemovableGeminiCornerPopup(
        visible = true,
        latestAiReply = latestAiText,
        isAiThinking = isAiThinking,
        onSendQuickPrompt = { viewModel.askGeminiAssistant(it) },
        onOpenFullAssistant = { viewModel.navigateTo(NavigationDestination.GEMINI_AI) },
        onDismissPopup = {
            viewModel.setAiPopupVisible(false)
            onDismissSnackbar()
        },
        modifier = modifier
    )
}

private val topBarTimeOnlyFormat = ThreadLocal.withInitial {
    java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
}
private val topBarDateTimeFormat = ThreadLocal.withInitial {
    java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault())
}

internal fun formatTopBarSyncTime(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return "Not synced"
    val nowCal = java.util.Calendar.getInstance()
    val syncCal = java.util.Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val sameDay = nowCal.get(java.util.Calendar.YEAR) == syncCal.get(java.util.Calendar.YEAR) &&
        nowCal.get(java.util.Calendar.DAY_OF_YEAR) == syncCal.get(java.util.Calendar.DAY_OF_YEAR)
    val formatter = if (sameDay) topBarTimeOnlyFormat.get() else topBarDateTimeFormat.get()
    return formatter?.format(java.util.Date(timestampMillis)) ?: ""
}

@Composable
fun MainTopAppBar(
    destination: NavigationDestination,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    appThemeMode: AppThemeMode = AppThemeMode.AUTO,
    onCycleThemeMode: () -> Unit = {},
    onToggleSunMode: () -> Unit = {},
    currentTechFirstName: String,
    hasAdminAccess: Boolean,
    syncInfo: com.example.data.repository.SyncInfo,
    isGoogleConnected: Boolean = false,
    liveWeather: LiveWeatherSnapshot? = null,
    onWeatherClick: () -> Unit = {},
    onTechBadgeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onWaterChemistryClick: () -> Unit = {},
    onChemicalsClick: () -> Unit = {},
    onEstimatingClick: () -> Unit = {},
    onSyncClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destinationLabel = remember(destination) {
        destination.name.replace('_', ' ').lowercase().split(' ')
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    }
    val subtitleText = if (hasAdminAccess) destinationLabel else "$destinationLabel • Field Tech"
    val isOfflineFirstMode = !syncInfo.isOnline || !isGoogleConnected
    val lastSyncFormatted = remember(syncInfo.lastSyncTimestamp) {
        formatTopBarSyncTime(syncInfo.lastSyncTimestamp)
    }
    val lastSyncPillText = if (syncInfo.isSyncing) {
        "Syncing..."
    } else {
        "Last Sync: $lastSyncFormatted"
    }
    val offlineModePillText = when {
        !syncInfo.isOnline && syncInfo.pendingCount > 0 -> "Offline-First • ${syncInfo.pendingCount} queued"
        !syncInfo.isOnline -> "Offline-First • Local DB"
        else -> "Offline-First • Local DB"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pool_water_header"),
        shadowElevation = 4.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactHeader = maxWidth < 480.dp

            Image(
                painter = painterResource(id = R.drawable.pool_water_header_scene_1794217036853),
                contentDescription = "Pool Water Scene Header",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )

            val isDarkHeader = LocalIsDarkTheme.current
            val headerGradientBrush = remember(appThemeMode, isDarkHeader) {
                Brush.horizontalGradient(
                    colors = resolveHeaderGradientColors(
                        themeMode = appThemeMode,
                        isDark = isDarkHeader
                    )
                )
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(headerGradientBrush)
            )

            val techBadgeContent: @Composable () -> Unit = {
                Surface(
                    onClick = onTechBadgeClick,
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xF2FFFFFF),
                    border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                    modifier = Modifier.testTag("top_tech_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "Active Tech",
                            modifier = Modifier.size(13.dp),
                            tint = Color(0xFF0B2562)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = currentTechFirstName,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0B2562),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            val utilityActionsContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasAdminAccess) {
                        IconButton(
                            onClick = onEstimatingClick,
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("top_action_estimating_page")
                        ) {
                            Icon(
                                imageVector = if (destination == NavigationDestination.INTELLIGENT_ESTIMATING) Icons.Filled.Calculate else Icons.Outlined.Calculate,
                                contentDescription = "Intelligent Estimating",
                                tint = if (destination == NavigationDestination.INTELLIGENT_ESTIMATING) Color(0xFF6EE7B7) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onCycleThemeMode,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("top_theme_mode_btn")
                    ) {
                        Icon(
                            imageVector = when (appThemeMode) {
                                AppThemeMode.AUTO -> Icons.Filled.BrightnessAuto
                                AppThemeMode.DARK -> Icons.Filled.DarkMode
                                AppThemeMode.LIGHT -> Icons.Filled.LightMode
                                AppThemeMode.SUN_GLARE -> Icons.Filled.WbSunny
                                AppThemeMode.EMERALD_OASIS -> Icons.Filled.WaterDrop
                                AppThemeMode.SUNSET_CORAL -> Icons.Filled.WbTwilight
                                AppThemeMode.OBSIDIAN_CARBON -> Icons.Filled.Contrast
                                AppThemeMode.DEEP_REEF -> Icons.Filled.Waves
                            },
                            contentDescription = "Theme: ${appThemeMode.label}",
                            tint = if (appThemeMode == AppThemeMode.SUN_GLARE) Color(0xFFFDE047) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (hasAdminAccess) {
                        IconButton(
                            onClick = onAccountClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("top_action_google_account")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountCircle,
                                contentDescription = "Cloud Account",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onSyncClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("top_action_cloud_sync")
                        ) {
                            if (syncInfo.isSyncing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White
                                )
                            } else {
                                BadgedBox(
                                    badge = {
                                        if (syncInfo.pendingCount > 0) {
                                            Badge { Text(syncInfo.pendingCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = when {
                                            !syncInfo.isOnline -> Icons.Filled.CloudOff
                                            !isGoogleConnected -> Icons.Filled.CloudUpload
                                            else -> Icons.Filled.CloudDone
                                        },
                                        contentDescription = if (!isGoogleConnected && syncInfo.isOnline) {
                                            "Sign in with Google to upload to Firebase"
                                        } else {
                                            syncInfo.message
                                        },
                                        tint = when {
                                            !syncInfo.isOnline -> Color(0xFFFF8A80)
                                            !isGoogleConnected -> Color(0xFFFDE68A)
                                            else -> Color.White
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("top_action_settings")
                        ) {
                            Icon(
                                imageVector = if (destination == NavigationDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            val greetingDateText = remember(syncInfo.lastSyncTimestamp) {
                LiveWeatherService.formatGreetingWithDate()
            }
            val majorAlertCount = liveWeather?.majorAlerts?.size ?: 0
            val weatherConditionIcon = when {
                majorAlertCount > 0 -> Icons.Filled.Warning
                liveWeather == null -> Icons.Filled.Radar
                liveWeather.weatherCode in setOf(95, 96, 99) -> Icons.Filled.Thunderstorm
                liveWeather.weatherCode in setOf(51, 53, 55, 61, 63, 65, 80, 81, 82) -> Icons.Filled.WaterDrop
                liveWeather.weatherCode in setOf(0, 1) -> if (liveWeather.isDay) Icons.Filled.WbSunny else Icons.Filled.DarkMode
                else -> Icons.Filled.Cloud
            }
            val weatherConditionTint = when {
                majorAlertCount > 0 -> Color(0xFFFEF08A)
                liveWeather == null -> Color(0xFF7DD3FC)
                liveWeather.weatherCode in setOf(95, 96, 99) -> Color(0xFFFDE047)
                liveWeather.weatherCode in setOf(51, 53, 55, 61, 63, 65, 80, 81, 82) -> Color(0xFF7DD3FC)
                liveWeather.weatherCode in setOf(0, 1) -> if (liveWeather.isDay) Color(0xFFFDE047) else Color(0xFFBAE6FD)
                else -> Color(0xFFE0F2FE)
            }
            val weatherSummaryText = when {
                majorAlertCount > 0 && liveWeather != null ->
                    "${liveWeather.temperatureF}°F • $majorAlertCount Alert${if (majorAlertCount == 1) "" else "s"}"
                liveWeather != null -> {
                    val rainSuffix = liveWeather.rainChancePct?.takeIf { it >= 25 }?.let { " • $it% rain" } ?: ""
                    "${liveWeather.temperatureF}°F • ${liveWeather.conditionLabel}$rainSuffix"
                }
                else -> "Live Weather & Radar"
            }

            val greetingPillContent: @Composable (Boolean) -> Unit = { fullWidth ->
                Surface(
                    shape = RoundedCornerShape(if (fullWidth) 12.dp else 999.dp),
                    color = Color(0x52031229),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                        .testTag("top_greeting_date_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(
                            horizontal = if (fullWidth) 13.dp else 12.dp,
                            vertical = if (fullWidth) 8.dp else 6.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WbSunny,
                            contentDescription = "Greeting and Date",
                            tint = Color(0xFFFDE047),
                            modifier = Modifier.size(if (fullWidth) 20.dp else 18.dp)
                        )
                        Text(
                            text = greetingDateText,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = if (fullWidth) 14.sp else 13.5.sp,
                                lineHeight = 19.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF8FAFC),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val weatherRadarPillContent: @Composable (Boolean) -> Unit = { fullWidth ->
                Surface(
                    onClick = onWeatherClick,
                    shape = RoundedCornerShape(if (fullWidth) 12.dp else 999.dp),
                    color = if (majorAlertCount > 0) Color(0xEB991B1B) else Color(0x66042A4E),
                    border = BorderStroke(
                        0.9.dp,
                        if (majorAlertCount > 0) Color(0xFFFCA5A5) else Color(0x667DD3FC)
                    ),
                    modifier = Modifier
                        .then(
                            if (fullWidth) {
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            } else {
                                Modifier.heightIn(min = 42.dp)
                            }
                        )
                        .testTag("top_weather_radar_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                            .padding(
                                horizontal = if (fullWidth) 12.dp else 12.dp,
                                vertical = if (fullWidth) 6.dp else 6.dp
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = if (fullWidth) Modifier.weight(1f) else Modifier
                        ) {
                            Icon(
                                imageVector = weatherConditionIcon,
                                contentDescription = "Open Live Weather Radar and Alerts",
                                tint = weatherConditionTint,
                                modifier = Modifier.size(if (fullWidth) 19.dp else 20.dp)
                            )
                            Text(
                                text = weatherSummaryText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = if (fullWidth) 14.sp else 14.sp,
                                    lineHeight = 18.sp
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (majorAlertCount > 0) Color(0x45FEF08A) else Color(0x4038BDF8),
                            border = BorderStroke(
                                1.dp,
                                if (majorAlertCount > 0) Color(0xAAFEF08A) else Color(0x887DD3FC)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Radar,
                                    contentDescription = null,
                                    tint = if (majorAlertCount > 0) Color(0xFFFEF08A) else Color(0xFFE0F2FE),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "RADAR",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (majorAlertCount > 0) Color(0xFFFEF08A) else Color(0xFFF0F9FF),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            val syncBadgesRowContent: @Composable (Boolean) -> Unit = { scrollable ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = if (scrollable) {
                        Modifier.horizontalScroll(rememberScrollState())
                    } else {
                        Modifier
                    }
                ) {
                    if (isOfflineFirstMode) {
                        Surface(
                            onClick = onSyncClick,
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xF5FFF3CD),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                            modifier = Modifier.testTag("top_offline_mode_indicator")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Storage,
                                    contentDescription = "Offline-First Local Database Mode",
                                    tint = Color(0xFFB45309),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = offlineModePillText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onSyncClick,
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x3D041C3C),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("top_last_sync_indicator")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = if (syncInfo.isSyncing) Icons.Filled.CloudSync else Icons.Filled.Schedule,
                                contentDescription = "Last Successful Sync Time",
                                tint = Color(0xFFBAE6FD),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = lastSyncPillText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF0F9FF),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isCompactHeader && !hasAdminAccess) {
                // Streamlined 2-row Field Tech compact header to maximize route & service screen real estate
                val hasPendingQueue = syncInfo.pendingCount > 0
                val isCompactOffline = !syncInfo.isOnline
                val compactSyncText = when {
                    syncInfo.isSyncing -> "Syncing"
                    hasPendingQueue -> "${syncInfo.pendingCount} queued"
                    isCompactOffline -> "Offline"
                    isOfflineFirstMode -> "Local"
                    else -> "Synced"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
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
                            if (showBackButton) {
                                IconButton(
                                    onClick = onBackClick,
                                    modifier = Modifier.testTag("top_nav_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Go Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                            }
                            val activeBrandName = com.example.ui.theme.LocalCompanyBranding.current.companyName.ifBlank { "Rainbow Pools" }
                            Image(
                                painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                                contentDescription = "$activeBrandName Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = destinationLabel,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 17.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$activeBrandName • Field Tech",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE0F7FA),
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
                            utilityActionsContent()
                            techBadgeContent()
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = onWeatherClick,
                            shape = RoundedCornerShape(11.dp),
                            color = if (majorAlertCount > 0) Color(0xEB991B1B) else Color(0x78035388),
                            border = BorderStroke(
                                1.dp,
                                if (majorAlertCount > 0) Color(0xFFFCA5A5) else Color(0x997DD3FC)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .testTag("top_weather_radar_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = weatherConditionIcon,
                                        contentDescription = "Open Live Weather Radar and Alerts",
                                        tint = weatherConditionTint,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = weatherSummaryText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (majorAlertCount > 0) Color(0x45FEF08A) else Color(0x4038BDF8),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (majorAlertCount > 0) Color(0xAAFEF08A) else Color(0x887DD3FC)
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Radar,
                                            contentDescription = null,
                                            tint = if (majorAlertCount > 0) Color(0xFFFEF08A) else Color(0xFFE0F2FE),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "RADAR",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (majorAlertCount > 0) Color(0xFFFEF08A) else Color(0xFFF0F9FF),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        val isSunModeActive = appThemeMode == AppThemeMode.SUN_GLARE
                        Surface(
                            onClick = onToggleSunMode,
                            shape = RoundedCornerShape(11.dp),
                            color = if (isSunModeActive) Color(0xFFFEF08A) else Color(0x55041C3C),
                            border = BorderStroke(
                                1.2.dp,
                                if (isSunModeActive) Color(0xFFD97706) else Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("top_sun_mode_toggle")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WbSunny,
                                    contentDescription = if (isSunModeActive) "Disable High-Contrast Sun Mode" else "Enable High-Contrast Sun Mode",
                                    tint = if (isSunModeActive) Color(0xFF78350F) else Color(0xFFFDE047),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isSunModeActive) "SUN ON" else "Sun",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSunModeActive) Color(0xFF78350F) else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Surface(
                            onClick = onSyncClick,
                            shape = RoundedCornerShape(11.dp),
                            color = when {
                                isOfflineFirstMode || isCompactOffline -> Color(0xF5FFF3CD)
                                hasPendingQueue -> Color(0x450284C7)
                                else -> Color(0x45041C3C)
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isOfflineFirstMode || isCompactOffline -> Color(0xFFF59E0B)
                                    hasPendingQueue -> Color(0xFF7DD3FC)
                                    else -> Color.White.copy(alpha = 0.28f)
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag(
                                    if (isOfflineFirstMode) "top_offline_mode_indicator"
                                    else "top_last_sync_indicator"
                                )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        syncInfo.isSyncing -> Icons.Filled.CloudSync
                                        isCompactOffline -> Icons.Filled.CloudOff
                                        hasPendingQueue -> Icons.Filled.CloudSync
                                        isOfflineFirstMode -> Icons.Filled.Storage
                                        else -> Icons.Filled.CloudDone
                                    },
                                    contentDescription = when {
                                        syncInfo.isSyncing -> "Syncing field data"
                                        isCompactOffline -> "Offline Mode"
                                        hasPendingQueue -> "${syncInfo.pendingCount} updates queued for sync"
                                        isOfflineFirstMode -> "Offline-First Local Database Mode"
                                        else -> "Sync Status"
                                    },
                                    tint = when {
                                        isOfflineFirstMode || isCompactOffline -> Color(0xFFB45309)
                                        hasPendingQueue -> Color(0xFF7DD3FC)
                                        else -> Color(0xFFBAE6FD)
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = compactSyncText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isOfflineFirstMode || isCompactOffline) Color(0xFF92400E) else Color(0xFFF0F9FF),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            } else if (isCompactHeader) {
                // Streamlined Admin compact phone header — sleeker height while keeping full admin controls & poolside readability
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            if (showBackButton) {
                                IconButton(
                                    onClick = onBackClick,
                                    modifier = Modifier.testTag("top_nav_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Go Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                            }
                            val compactBrandName = com.example.ui.theme.LocalCompanyBranding.current.companyName.ifBlank { "Rainbow Pools" }
                            Image(
                                painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                                contentDescription = "$compactBrandName Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = compactBrandName,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp, lineHeight = 18.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE0F7FA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        techBadgeContent()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x66041C3C),
                            border = BorderStroke(1.dp, Color(0x88BAE6FD)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("top_greeting_date_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WbSunny,
                                    contentDescription = "Greeting and Date",
                                    tint = Color(0xFFFDE047),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = greetingDateText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
                                        lineHeight = 16.sp
                                    ),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        utilityActionsContent()
                    }

                    weatherRadarPillContent(true)
                    syncBadgesRowContent(true)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.widthIn(min = 132.dp, max = 232.dp)
                    ) {
                        if (showBackButton) {
                            IconButton(
                                onClick = onBackClick,
                                modifier = Modifier.testTag("top_nav_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Go Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        val desktopBrandName = com.example.ui.theme.LocalCompanyBranding.current.companyName.ifBlank { "Rainbow Pools" }
                        Image(
                            painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                            contentDescription = "$desktopBrandName Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = desktopBrandName,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = Color(0xFFE0F7FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        greetingPillContent(false)
                        weatherRadarPillContent(false)
                        syncBadgesRowContent(false)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        techBadgeContent()
                        utilityActionsContent()
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.8.dp,
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
fun MainBottomNavBar(
    destination: NavigationDestination,
    hasAdminAccess: Boolean,
    onNavigate: (NavigationDestination) -> Unit,
    onOpenWaterChemistry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_nav_bar")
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
            if (hasAdminAccess) {
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.ROUTE,
                    onClick = { onNavigate(NavigationDestination.ROUTE) },
                    icon = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                    contentDescription = "Route",
                    label = "Route",
                    modifier = Modifier.weight(1f).testTag("nav_item_route")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.MAPS,
                    onClick = { onNavigate(NavigationDestination.MAPS) },
                    icon = if (destination == NavigationDestination.MAPS) Icons.Filled.Map else Icons.Outlined.Map,
                    contentDescription = "Route Maps",
                    label = "Maps",
                    modifier = Modifier.weight(1f).testTag("nav_item_maps")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.TECH_DASHBOARD,
                    onClick = { onNavigate(NavigationDestination.TECH_DASHBOARD) },
                    icon = if (destination == NavigationDestination.TECH_DASHBOARD) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                    contentDescription = "Weekly Progress",
                    label = "Progress",
                    modifier = Modifier.weight(1f).testTag("nav_item_tech_dashboard")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.CUSTOMERS,
                    onClick = { onNavigate(NavigationDestination.CUSTOMERS) },
                    icon = if (destination == NavigationDestination.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                    contentDescription = "Accounts",
                    label = "Accounts",
                    modifier = Modifier.weight(1f).testTag("nav_item_customers")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.SERVICE,
                    onClick = { onNavigate(NavigationDestination.SERVICE) },
                    icon = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                    contentDescription = "Service Pool",
                    label = "Service",
                    modifier = Modifier.weight(1f).testTag("nav_item_service")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.ADMIN_ROUTES,
                    onClick = { onNavigate(NavigationDestination.ADMIN_ROUTES) },
                    icon = if (destination == NavigationDestination.ADMIN_ROUTES) Icons.Filled.EditCalendar else Icons.Outlined.EditCalendar,
                    contentDescription = "Admin",
                    label = "Admin",
                    modifier = Modifier.weight(1f).testTag("nav_item_admin_routes")
                )
            } else {
                // Field Cleaning / Service Technician View: Strictly scoped to Daily Route, Maps, and Service Pool
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.ROUTE,
                    onClick = { onNavigate(NavigationDestination.ROUTE) },
                    icon = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                    contentDescription = "Route",
                    label = "Route",
                    modifier = Modifier.weight(1f).testTag("nav_item_route")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.MAPS,
                    onClick = { onNavigate(NavigationDestination.MAPS) },
                    icon = if (destination == NavigationDestination.MAPS) Icons.Filled.Map else Icons.Outlined.Map,
                    contentDescription = "Route Maps",
                    label = "Maps",
                    modifier = Modifier.weight(1f).testTag("nav_item_maps")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.SERVICE,
                    onClick = { onNavigate(NavigationDestination.SERVICE) },
                    icon = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                    contentDescription = "Service Pool",
                    label = "Service",
                    modifier = Modifier.weight(1f).testTag("nav_item_service")
                )
                CompactBottomNavItem(
                    selected = destination == NavigationDestination.TECH_EXTRAS,
                    onClick = { onNavigate(NavigationDestination.TECH_EXTRAS) },
                    icon = if (destination == NavigationDestination.TECH_EXTRAS) Icons.Filled.GridView else Icons.Outlined.GridView,
                    contentDescription = "More & Tech Extras",
                    label = "More",
                    modifier = Modifier.weight(1f).testTag("nav_item_extras")
                )
            }
        }
        }
    }
}

@Composable
private fun CompactBottomNavItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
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
fun MainSideNavigationRail(
    destination: NavigationDestination,
    hasAdminAccess: Boolean,
    onNavigate: (NavigationDestination) -> Unit,
    onOpenWaterChemistry: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxHeight().testTag("tablet_nav_rail")
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Spacer(modifier = Modifier.height(8.dp))
        NavigationRailItem(
            selected = destination == NavigationDestination.ROUTE,
            onClick = { onNavigate(NavigationDestination.ROUTE) },
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                    contentDescription = "Route"
                )
            },
            label = { Text("Route") },
            modifier = Modifier.testTag("nav_rail_route")
        )
        NavigationRailItem(
            selected = destination == NavigationDestination.MAPS,
            onClick = { onNavigate(NavigationDestination.MAPS) },
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.MAPS) Icons.Filled.Map else Icons.Outlined.Map,
                    contentDescription = "Route Maps"
                )
            },
            label = { Text("Maps") },
            modifier = Modifier.testTag("nav_rail_maps")
        )
        NavigationRailItem(
            selected = destination == NavigationDestination.SERVICE,
            onClick = { onNavigate(NavigationDestination.SERVICE) },
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                    contentDescription = "Service"
                )
            },
            label = { Text("Service") },
            modifier = Modifier.testTag("nav_rail_service")
        )
        NavigationRailItem(
            selected = destination == NavigationDestination.TECH_EXTRAS,
            onClick = { onNavigate(NavigationDestination.TECH_EXTRAS) },
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.TECH_EXTRAS) Icons.Filled.GridView else Icons.Outlined.GridView,
                    contentDescription = "More & Tech Extras"
                )
            },
            label = { Text("More") },
            modifier = Modifier.testTag("nav_rail_extras")
        )
        if (hasAdminAccess) {
            NavigationRailItem(
                selected = destination == NavigationDestination.INTELLIGENT_ESTIMATING,
                onClick = { onNavigate(NavigationDestination.INTELLIGENT_ESTIMATING) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.INTELLIGENT_ESTIMATING) Icons.Filled.Calculate else Icons.Outlined.Calculate,
                        contentDescription = "Intelligent Estimating"
                    )
                },
                label = { Text("Estimate") },
                modifier = Modifier.testTag("nav_rail_estimating")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.TECH_DASHBOARD,
                onClick = { onNavigate(NavigationDestination.TECH_DASHBOARD) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.TECH_DASHBOARD) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                        contentDescription = "Progress"
                    )
                },
                label = { Text("Progress") },
                modifier = Modifier.testTag("nav_rail_tech_dashboard")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.CHEMICALS,
                onClick = { onNavigate(NavigationDestination.CHEMICALS) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.CHEMICALS) Icons.Filled.Science else Icons.Outlined.Science,
                        contentDescription = "Chemicals"
                    )
                },
                label = { Text("Chemicals") },
                modifier = Modifier.testTag("nav_rail_chemicals")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.GEMINI_AI,
                onClick = { onNavigate(NavigationDestination.GEMINI_AI) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.GEMINI_AI) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                        contentDescription = "Gemini"
                    )
                },
                label = { Text("Gemini") },
                modifier = Modifier.testTag("nav_rail_gemini_ai")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.CUSTOMERS,
                onClick = { onNavigate(NavigationDestination.CUSTOMERS) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                        contentDescription = "Accounts"
                    )
                },
                label = { Text("Accounts") },
                modifier = Modifier.testTag("nav_rail_customers")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.CUSTOMER_MANAGEMENT,
                onClick = { onNavigate(NavigationDestination.CUSTOMER_MANAGEMENT) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.CUSTOMER_MANAGEMENT) Icons.Filled.ManageAccounts else Icons.Outlined.ManageAccounts,
                        contentDescription = "Clients CRM"
                    )
                },
                label = { Text("Clients") },
                modifier = Modifier.testTag("nav_rail_customer_management")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.ADMIN_ROUTES,
                onClick = { onNavigate(NavigationDestination.ADMIN_ROUTES) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.ADMIN_ROUTES) Icons.Filled.EditCalendar else Icons.Outlined.EditCalendar,
                        contentDescription = "Admin"
                    )
                },
                label = { Text("Admin") },
                modifier = Modifier.testTag("nav_rail_admin_routes")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.INVOICES,
                onClick = { onNavigate(NavigationDestination.INVOICES) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.INVOICES) Icons.Filled.Paid else Icons.Outlined.Paid,
                        contentDescription = "Billing"
                    )
                },
                label = { Text("Billing") },
                modifier = Modifier.testTag("nav_rail_invoices")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.PORTAL,
                onClick = { onNavigate(NavigationDestination.PORTAL) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.PORTAL) Icons.Filled.OpenInBrowser else Icons.Outlined.OpenInBrowser,
                        contentDescription = "Portal"
                    )
                },
                label = { Text("Portal") },
                modifier = Modifier.testTag("nav_rail_portal")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.EXECUTIVE_HUB,
                onClick = { onNavigate(NavigationDestination.EXECUTIVE_HUB) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.EXECUTIVE_HUB) Icons.Filled.Insights else Icons.Outlined.Insights,
                        contentDescription = "Executive Hub"
                    )
                },
                label = { Text("Exec Hub") },
                modifier = Modifier.testTag("nav_rail_executive_hub")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.ENTERPRISE_SUITE,
                onClick = { onNavigate(NavigationDestination.ENTERPRISE_SUITE) },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Thunderstorm,
                        contentDescription = "Enterprise Suite"
                    )
                },
                label = { Text("Suite") },
                modifier = Modifier.testTag("nav_rail_enterprise_suite")
            )
            NavigationRailItem(
                selected = destination == NavigationDestination.SETTINGS,
                onClick = { onNavigate(NavigationDestination.SETTINGS) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                        contentDescription = "Settings"
                    )
                },
                label = { Text("Settings") },
                modifier = Modifier.testTag("nav_rail_settings")
            )
        }
        }
    }
}

@Composable
private fun AdminRestrictedFallbackCard(
    featureTitle: String,
    onBackToRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("admin_restricted_fallback"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "$featureTitle — Admin Only",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Field service technicians only have access to daily routes, water chemistry, and service logs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onBackToRoute,
                    modifier = Modifier.testTag("restricted_back_to_route_btn")
                ) {
                    Text("Back to Daily Route")
                }
            }
        }
    }
}

@Composable
private fun ScreenContent(
    destination: NavigationDestination,
    currentUserId: String,
    viewModel: MainViewModel,
    hasAdminAccess: Boolean,
    onTriggerBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Instant single-frame screen switch (avoids 300ms Crossfade double-composition lag on touch)
    Box(modifier = modifier) {
        when (destination) {
            NavigationDestination.ROUTE -> {
                RouteScreen(
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess,
                    onStartService = { customer ->
                        viewModel.startServiceForCustomer(customer)
                    }
                )
            }
            NavigationDestination.MAPS -> {
                MapsScreen(
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess,
                    onStartService = { customer ->
                        viewModel.startServiceForCustomer(customer)
                    },
                    onNavigateBackToRoute = {
                        viewModel.navigateBack()
                    }
                )
            }
            NavigationDestination.TECH_DASHBOARD -> {
                if (hasAdminAccess) {
                    TechnicianDashboardScreen(
                        viewModel = viewModel,
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Team Progress & Analytics",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.CUSTOMERS -> {
                if (hasAdminAccess) {
                    CustomersScreen(
                        viewModel = viewModel,
                        hasAdminAccess = true,
                        onStartService = { customer ->
                            viewModel.startServiceForCustomer(customer)
                        }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Customer Accounts",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.CHEMICALS -> {
                if (hasAdminAccess) {
                    ChemicalsScreen(
                        viewModel = viewModel,
                        hasAdminAccess = true
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Chemicals & Inventory",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.CUSTOMER_MANAGEMENT -> {
                if (hasAdminAccess) {
                    CustomerManagementScreen(
                        mainViewModel = viewModel,
                        currentUserId = currentUserId,
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Client Directory",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.ADMIN_ROUTES -> {
                if (hasAdminAccess) {
                    AdminRoutesScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Admin Routes & Dispatch",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.TECH_LOGIN -> {
                TechnicianLoginScreen(viewModel = viewModel)
            }
            NavigationDestination.GEMINI_AI -> {
                if (hasAdminAccess) {
                    GeminiAssistantScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Gemini AI Assistant",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.SERVICE -> {
                ServiceReportScreen(
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess
                )
            }
            NavigationDestination.PORTAL -> {
                if (hasAdminAccess) {
                    CustomerPortalScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Customer Portal",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.INVOICES -> {
                if (hasAdminAccess) {
                    InvoicesScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Billing & Invoices",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.SETTINGS -> {
                if (hasAdminAccess) {
                    SettingsScreen(
                        viewModel = viewModel,
                        onTestBiometric = onTriggerBiometric
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Business & Stripe Settings",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.WATER_CHEMISTRY -> {
                WaterChemistryInputScreen(
                    mainViewModel = viewModel,
                    currentUserId = currentUserId,
                    onNavigateBack = { viewModel.navigateBack() }
                )
            }
            NavigationDestination.TEAM_CHAT -> {
                com.example.ui.screens.TeamChatScreen(
                    viewModel = viewModel,
                    currentUserId = currentUserId,
                    hasAdminAccess = hasAdminAccess,
                    onNavigateBack = { viewModel.navigateBack() }
                )
            }
            NavigationDestination.EXECUTIVE_HUB -> {
                if (hasAdminAccess) {
                    com.example.ui.screens.ExecutiveOperationsHubScreen(
                        viewModel = viewModel,
                        onNavigateBack = { viewModel.navigateBack() },
                        onNavigateToDestination = { dest -> viewModel.navigateTo(dest) }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Executive Operations Hub",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.ENTERPRISE_SUITE -> {
                com.example.ui.screens.PlatformUpgradesScreen(
                    viewModel = viewModel,
                    onNavigateBack = { viewModel.navigateBack() }
                )
            }
            NavigationDestination.INTELLIGENT_ESTIMATING -> {
                if (hasAdminAccess) {
                    com.example.ui.screens.IntelligentEstimatingScreen(
                        viewModel = viewModel,
                        hasAdminAccess = true,
                        onNavigateBack = { viewModel.navigateBack() }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Intelligent Estimating",
                        onBackToRoute = { viewModel.navigateBack() }
                    )
                }
            }
            NavigationDestination.TECH_EXTRAS -> {
                com.example.ui.screens.TechExtrasScreen(
                    viewModel = viewModel,
                    onNavigateTo = { dest -> viewModel.navigateTo(dest) },
                    onOpenWaterChemistry = { viewModel.openWaterChemistryForCustomer() },
                    onNavigateBack = { viewModel.navigateBack() }
                )
            }
        }
    }
}
