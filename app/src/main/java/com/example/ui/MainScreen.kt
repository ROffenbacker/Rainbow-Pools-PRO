package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.screens.CustomerPortalScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.RouteScreen
import com.example.ui.screens.ServiceReportScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onTriggerBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destination by viewModel.currentDestination.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collectLatest { event ->
            snackbarHostState.showSnackbar(event.message)
        }
    }

    if (isAppLocked) {
        BiometricLockOverlay(
            onTriggerBiometric = onTriggerBiometric,
            onPinEntered = { pin ->
                viewModel.unlockAppWithPin(pin)
            }
        )
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text(
                                    text = "Rainbow Pools",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "• ${destination.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                    OfflineSyncBanner(
                        syncInfo = syncInfo,
                        onSyncNow = { viewModel.syncCloudNow() }
                    )
                }
            },
            bottomBar = {
                if (!isTablet) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("bottom_nav_bar")
                    ) {
                        NavigationBarItem(
                            selected = destination == NavigationDestination.ROUTE,
                            onClick = { viewModel.navigateTo(NavigationDestination.ROUTE) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                                    contentDescription = "Routes"
                                )
                            },
                            label = { Text("Route") },
                            modifier = Modifier.testTag("nav_item_route")
                        )
                        NavigationBarItem(
                            selected = destination == NavigationDestination.CUSTOMERS,
                            onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMERS) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                                    contentDescription = "Accounts"
                                )
                            },
                            label = { Text("Accounts") },
                            modifier = Modifier.testTag("nav_item_customers")
                        )
                        NavigationBarItem(
                            selected = destination == NavigationDestination.SERVICE,
                            onClick = { viewModel.navigateTo(NavigationDestination.SERVICE) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                                    contentDescription = "Service"
                                )
                            },
                            label = { Text("Service") },
                            modifier = Modifier.testTag("nav_item_service")
                        )
                        NavigationBarItem(
                            selected = destination == NavigationDestination.PORTAL,
                            onClick = { viewModel.navigateTo(NavigationDestination.PORTAL) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.PORTAL) Icons.Filled.OpenInBrowser else Icons.Outlined.OpenInBrowser,
                                    contentDescription = "Portal"
                                )
                            },
                            label = { Text("Portal") },
                            modifier = Modifier.testTag("nav_item_portal")
                        )
                        NavigationBarItem(
                            selected = destination == NavigationDestination.INVOICES,
                            onClick = { viewModel.navigateTo(NavigationDestination.INVOICES) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.INVOICES) Icons.Filled.Paid else Icons.Outlined.Paid,
                                    contentDescription = "Billing"
                                )
                            },
                            label = { Text("Billing") },
                            modifier = Modifier.testTag("nav_item_invoices")
                        )
                        NavigationBarItem(
                            selected = destination == NavigationDestination.SETTINGS,
                            onClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings"
                                )
                            },
                            label = { Text("Settings") },
                            modifier = Modifier.testTag("nav_item_settings")
                        )
                    }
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
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight().testTag("tablet_nav_rail")
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        NavigationRailItem(
                            selected = destination == NavigationDestination.ROUTE,
                            onClick = { viewModel.navigateTo(NavigationDestination.ROUTE) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.ROUTE) Icons.Filled.Route else Icons.Outlined.Route,
                                    contentDescription = "Routes"
                                )
                            },
                            label = { Text("Route") }
                        )
                        NavigationRailItem(
                            selected = destination == NavigationDestination.CUSTOMERS,
                            onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMERS) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                                    contentDescription = "Accounts"
                                )
                            },
                            label = { Text("Accounts") }
                        )
                        NavigationRailItem(
                            selected = destination == NavigationDestination.SERVICE,
                            onClick = { viewModel.navigateTo(NavigationDestination.SERVICE) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.SERVICE) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                                    contentDescription = "Service"
                                )
                            },
                            label = { Text("Service") }
                        )
                        NavigationRailItem(
                            selected = destination == NavigationDestination.PORTAL,
                            onClick = { viewModel.navigateTo(NavigationDestination.PORTAL) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.PORTAL) Icons.Filled.OpenInBrowser else Icons.Outlined.OpenInBrowser,
                                    contentDescription = "Portal"
                                )
                            },
                            label = { Text("Portal") }
                        )
                        NavigationRailItem(
                            selected = destination == NavigationDestination.INVOICES,
                            onClick = { viewModel.navigateTo(NavigationDestination.INVOICES) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.INVOICES) Icons.Filled.Paid else Icons.Outlined.Paid,
                                    contentDescription = "Billing"
                                )
                            },
                            label = { Text("Billing") }
                        )
                        NavigationRailItem(
                            selected = destination == NavigationDestination.SETTINGS,
                            onClick = { viewModel.navigateTo(NavigationDestination.SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (destination == NavigationDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings"
                                )
                            },
                            label = { Text("Settings") }
                        )
                    }

                    ScreenContent(
                        destination = destination,
                        viewModel = viewModel,
                        onTriggerBiometric = onTriggerBiometric,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                ScreenContent(
                    destination = destination,
                    viewModel = viewModel,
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
private fun ScreenContent(
    destination: NavigationDestination,
    viewModel: MainViewModel,
    onTriggerBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    Crossfade(targetState = destination, modifier = modifier) { dest ->
        when (dest) {
            NavigationDestination.ROUTE -> {
                RouteScreen(
                    viewModel = viewModel,
                    onStartService = { customer ->
                        viewModel.startServiceForCustomer(customer)
                    }
                )
            }
            NavigationDestination.CUSTOMERS -> {
                CustomersScreen(
                    viewModel = viewModel,
                    onStartService = { customer ->
                        viewModel.startServiceForCustomer(customer)
                    }
                )
            }
            NavigationDestination.SERVICE -> {
                ServiceReportScreen(viewModel = viewModel)
            }
            NavigationDestination.PORTAL -> {
                CustomerPortalScreen(viewModel = viewModel)
            }
            NavigationDestination.INVOICES -> {
                InvoicesScreen(viewModel = viewModel)
            }
            NavigationDestination.SETTINGS -> {
                SettingsScreen(
                    viewModel = viewModel,
                    onTestBiometric = onTriggerBiometric
                )
            }
        }
    }
}
