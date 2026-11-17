package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.screens.AdminRoutesScreen
import com.example.ui.screens.ChemicalsScreen
import com.example.ui.screens.CustomerManagementScreen
import com.example.ui.screens.CustomerPortalScreen
import com.example.ui.screens.CustomerProfileDialog
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.GeminiAssistantScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.RouteScreen
import com.example.ui.screens.ServiceReportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TechnicianDashboardScreen
import com.example.ui.screens.TechnicianLoginScreen
import com.example.ui.screens.WaterChemistryInputScreen
import com.example.ui.screens.onGoogleSignInClicked
import com.example.ui.screens.signOutFirebase
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.collectLatest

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

    // 2. States & ViewModels
    val destination by viewModel.currentDestination.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val isTechnicianAuthenticated by viewModel.isTechnicianAuthenticated.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsState()
    val selectedCustomerProfile by viewModel.selectedCustomerProfile.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showAccountDialog by remember { mutableStateOf(false) }
    var isConnectingGoogle by remember { mutableStateOf(false) }
    var googleConnectError by remember { mutableStateOf<String?>(null) }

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

    // 3. Global Clickable Customer Profile Modal (Opens when tapping accounts on any screen)
    if (selectedCustomerProfile != null) {
        val customer = selectedCustomerProfile!!
        val customerReports = allReports.filter { it.customerId == customer.id }
        CustomerProfileDialog(
            customer = customer,
            serviceReports = customerReports,
            technicians = allTechnicians,
            hasAdminAccess = hasAdminAccess,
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

    // Optional Google Account & Cloud Sync Dialog
    if (showAccountDialog) {
        val user = firebaseUser
        AlertDialog(
            onDismissRequest = {
                if (!isConnectingGoogle) {
                    showAccountDialog = false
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
                    Text(
                        text = if (user != null) "Rainbow Pools Cloud Account" else "Device Mode & Cloud Sync",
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
                            text = "Routes, customer accounts, water chemistry, and reports work completely offline and are saved locally on this device. Google Sign-In is optional for multi-device Cloud Sync.",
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
                            Text("Connect Google (Optional)")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isConnectingGoogle,
                    onClick = {
                        showAccountDialog = false
                        googleConnectError = null
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            topBar = {
                MainTopAppBar(
                    destination = destination,
                    currentTechFirstName = currentTech.name.split(" ").firstOrNull() ?: currentTech.name,
                    hasAdminAccess = hasAdminAccess,
                    syncInfo = syncInfo,
                    onTechBadgeClick = { viewModel.navigateTo(NavigationDestination.TECH_LOGIN) },
                    onAccountClick = { showAccountDialog = true },
                    onWaterChemistryClick = { viewModel.openWaterChemistryForCustomer() },
                    onChemicalsClick = { viewModel.navigateTo(NavigationDestination.CHEMICALS) },
                    onSyncClick = { viewModel.syncCloudNow() },
                    onSettingsClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) }
                )
            },
            bottomBar = {
                if (!isTablet) {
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
            if (isTablet) {
                // Adaptive layout for tablets: Side NavigationRail + Main Content
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    MainSideNavigationRail(
                        destination = destination,
                        hasAdminAccess = hasAdminAccess,
                        onNavigate = { viewModel.navigateTo(it) },
                        onOpenWaterChemistry = { viewModel.openWaterChemistryForCustomer() }
                    )

                    ScreenContent(
                        destination = destination,
                        currentUserId = currentUserId,
                        viewModel = viewModel,
                        hasAdminAccess = hasAdminAccess,
                        onTriggerBiometric = onTriggerBiometric,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                ScreenContent(
                    destination = destination,
                    currentUserId = currentUserId,
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess,
                    onTriggerBiometric = onTriggerBiometric,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
fun MainTopAppBar(
    destination: NavigationDestination,
    currentTechFirstName: String,
    hasAdminAccess: Boolean,
    syncInfo: com.example.data.repository.SyncInfo,
    onTechBadgeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onWaterChemistryClick: () -> Unit,
    onChemicalsClick: () -> Unit,
    onSyncClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pool_water_header"),
        shadowElevation = 4.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.pool_water_header_scene_1794217036853),
                contentDescription = "Pool Water Scene Header",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEE0B1F4D),
                                Color(0xCC026AA7),
                                Color(0xAA009CDE)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(62.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                        contentDescription = "Rainbow Pools Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rainbow Pools",
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = destination.name.replace('_', ' ').lowercase().split(' ')
                                .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Color(0xFFE0F7FA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        onClick = onTechBadgeClick,
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xF2FFFFFF),
                        border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                        modifier = Modifier.testTag("top_tech_badge")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = "Active Tech",
                                modifier = Modifier.size(13.dp),
                                tint = Color(0xFF0B2562)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = currentTechFirstName,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0B2562),
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = onAccountClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("top_action_google_account")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = "Cloud Account",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = onWaterChemistryClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("top_action_water_chemistry")
                    ) {
                        Icon(
                            imageVector = if (destination == NavigationDestination.WATER_CHEMISTRY) Icons.Filled.WaterDrop else Icons.Outlined.WaterDrop,
                            contentDescription = "Water Chemistry Readings",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onChemicalsClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("top_action_chemicals")
                    ) {
                        Icon(
                            imageVector = if (destination == NavigationDestination.CHEMICALS) Icons.Filled.Science else Icons.Outlined.Science,
                            contentDescription = "Chemical Stock & Formulas",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (hasAdminAccess) {
                        IconButton(
                            onClick = onSyncClick,
                            modifier = Modifier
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
                                        imageVector = if (syncInfo.isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                        contentDescription = syncInfo.message,
                                        tint = if (!syncInfo.isOnline) Color(0xFFFF8A80) else Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("top_action_settings")
                        ) {
                            Icon(
                                imageVector = if (destination == NavigationDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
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
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = modifier.testTag("bottom_nav_bar")
    ) {
        if (hasAdminAccess) {
            NavigationBarItem(
                selected = destination == NavigationDestination.ROUTE,
                onClick = { onNavigate(NavigationDestination.ROUTE) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                        contentDescription = "Route"
                    )
                },
                label = { Text("Route", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_route")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.TECH_DASHBOARD,
                onClick = { onNavigate(NavigationDestination.TECH_DASHBOARD) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.TECH_DASHBOARD) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                        contentDescription = "Weekly Progress"
                    )
                },
                label = { Text("Progress", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_tech_dashboard")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.CUSTOMERS,
                onClick = { onNavigate(NavigationDestination.CUSTOMERS) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                        contentDescription = "Accounts"
                    )
                },
                label = { Text("Accounts", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_customers")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.SERVICE,
                onClick = { onNavigate(NavigationDestination.SERVICE) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                        contentDescription = "Service Pool"
                    )
                },
                label = { Text("Service", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_service")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.ADMIN_ROUTES,
                onClick = { onNavigate(NavigationDestination.ADMIN_ROUTES) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.ADMIN_ROUTES) Icons.Filled.EditCalendar else Icons.Outlined.EditCalendar,
                        contentDescription = "Admin"
                    )
                },
                label = { Text("Admin", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_admin_routes")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.GEMINI_AI,
                onClick = { onNavigate(NavigationDestination.GEMINI_AI) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.GEMINI_AI) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                        contentDescription = "Gemini"
                    )
                },
                label = { Text("Gemini", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_gemini_ai")
            )
        } else {
            // Field Cleaning / Service Technician View: Daily Route, Service Pool, Water Chems, Truck Chems, Personal Progress
            NavigationBarItem(
                selected = destination == NavigationDestination.ROUTE,
                onClick = { onNavigate(NavigationDestination.ROUTE) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                        contentDescription = "Route"
                    )
                },
                label = { Text("Route", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_route")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.SERVICE,
                onClick = { onNavigate(NavigationDestination.SERVICE) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                        contentDescription = "Service Pool"
                    )
                },
                label = { Text("Service", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_service")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.WATER_CHEMISTRY,
                onClick = onOpenWaterChemistry,
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.WATER_CHEMISTRY) Icons.Filled.WaterDrop else Icons.Outlined.WaterDrop,
                        contentDescription = "Water Chemistry"
                    )
                },
                label = { Text("Water", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_water_chemistry")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.CHEMICALS,
                onClick = { onNavigate(NavigationDestination.CHEMICALS) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.CHEMICALS) Icons.Filled.Science else Icons.Outlined.Science,
                        contentDescription = "Truck Chemicals"
                    )
                },
                label = { Text("Chems", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_chemicals")
            )
            NavigationBarItem(
                selected = destination == NavigationDestination.TECH_DASHBOARD,
                onClick = { onNavigate(NavigationDestination.TECH_DASHBOARD) },
                icon = {
                    Icon(
                        imageVector = if (destination == NavigationDestination.TECH_DASHBOARD) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                        contentDescription = "Weekly Progress"
                    )
                },
                label = { Text("Progress", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("nav_item_tech_dashboard")
            )
        }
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
            selected = destination == NavigationDestination.WATER_CHEMISTRY,
            onClick = onOpenWaterChemistry,
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.WATER_CHEMISTRY) Icons.Filled.WaterDrop else Icons.Outlined.WaterDrop,
                    contentDescription = "Water Test"
                )
            },
            label = { Text("Water Test") },
            modifier = Modifier.testTag("nav_rail_water_chemistry")
        )
        NavigationRailItem(
            selected = destination == NavigationDestination.CHEMICALS,
            onClick = { onNavigate(NavigationDestination.CHEMICALS) },
            icon = {
                Icon(
                    imageVector = if (destination == NavigationDestination.CHEMICALS) Icons.Filled.Science else Icons.Outlined.Science,
                    contentDescription = "Chems"
                )
            },
            label = { Text(if (hasAdminAccess) "Chemicals" else "Chems") },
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
        if (hasAdminAccess) {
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
    Crossfade(targetState = destination, modifier = modifier) { dest ->
        when (dest) {
            NavigationDestination.ROUTE -> {
                RouteScreen(
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess,
                    onStartService = { customer ->
                        viewModel.startServiceForCustomer(customer)
                    }
                )
            }
            NavigationDestination.TECH_DASHBOARD -> {
                TechnicianDashboardScreen(
                    viewModel = viewModel,
                    onNavigateBack = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                )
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
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                    )
                }
            }
            NavigationDestination.CHEMICALS -> {
                ChemicalsScreen(
                    viewModel = viewModel,
                    hasAdminAccess = hasAdminAccess
                )
            }
            NavigationDestination.CUSTOMER_MANAGEMENT -> {
                if (hasAdminAccess) {
                    CustomerManagementScreen(
                        mainViewModel = viewModel,
                        currentUserId = currentUserId,
                        onNavigateBack = { viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES) }
                    )
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Client Directory",
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                    )
                }
            }
            NavigationDestination.ADMIN_ROUTES -> {
                if (hasAdminAccess) {
                    AdminRoutesScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Admin Routes & Dispatch",
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                    )
                }
            }
            NavigationDestination.TECH_LOGIN -> {
                TechnicianLoginScreen(viewModel = viewModel)
            }
            NavigationDestination.GEMINI_AI -> {
                GeminiAssistantScreen(viewModel = viewModel)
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
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                    )
                }
            }
            NavigationDestination.INVOICES -> {
                if (hasAdminAccess) {
                    InvoicesScreen(viewModel = viewModel)
                } else {
                    AdminRestrictedFallbackCard(
                        featureTitle = "Billing & Invoices",
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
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
                        onBackToRoute = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                    )
                }
            }
            NavigationDestination.WATER_CHEMISTRY -> {
                WaterChemistryInputScreen(
                    mainViewModel = viewModel,
                    currentUserId = currentUserId,
                    onNavigateBack = { viewModel.navigateTo(NavigationDestination.ROUTE) }
                )
            }
        }
    }
}
