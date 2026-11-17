package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import com.example.service.RouteTrackingService
import com.example.ui.components.DailyRouteMapCard
import com.example.ui.components.WeeklyScheduleVisualization
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Switch
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Customer
import com.example.data.model.Technician
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import java.util.UUID

private val DAYS_OF_WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminRoutesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val allCustomers by viewModel.allCustomers.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val isAdminAuthenticated by viewModel.isAdminAuthenticated.collectAsState()
    val aiRouteAnalysis by viewModel.aiRouteAnalysis.collectAsState()
    val isAnalyzingRoutes by viewModel.isAnalyzingRoutes.collectAsState()
    val trackingState by RouteTrackingService.trackingState.collectAsState()

    var selectedTab by remember { mutableStateOf(0) } // 0: Route Days & AI, 1: Technicians & PINs, 2: Chemicals & Reports
    var adminPinInput by remember { mutableStateOf("") }
    var adminPinError by remember { mutableStateOf<String?>(null) }
    val hasAdminAccess = currentTech.isLead || isAdminAuthenticated

    // Route Tab States
    var selectedDay by remember { mutableStateOf(MainViewModel.getTodayDayOfWeek()) }
    var customerToReassign by remember { mutableStateOf<Customer?>(null) }
    var showAssignCustomerDialog by remember { mutableStateOf(false) }
    var showAssignRouteTechDialog by remember { mutableStateOf(false) }

    // Tech Management States
    var showAddTechDialog by remember { mutableStateOf(false) }
    var techToEdit by remember { mutableStateOf<Technician?>(null) }
    var techToChangePin by remember { mutableStateOf<Technician?>(null) }
    var techToDelete by remember { mutableStateOf<Technician?>(null) }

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
            .sortedBy { it.stopOrder }
    }

    // Determine current route technician from customers or fallback
    val currentRouteTech = customersForSelectedDay.firstOrNull()?.assignedTechnician?.ifBlank { "Robert Offenbacker" } ?: "Robert Offenbacker"

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditCalendar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Admin Operations",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        FilledTonalButton(
                            onClick = { viewModel.navigateTo(NavigationDestination.TECH_LOGIN) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tech PINs", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Customer Management (Firestore CRM) Quick Action
            item {
                FilledTonalButton(
                    onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMER_MANAGEMENT) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_open_customer_management_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.ManageAccounts,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Manage Client Profiles (Firestore CRM)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Top Section Tabs (Stacked icon + label so 4 tabs never wrap or collide)
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    val tabs = listOf(
                        Triple(0, "Routes", Icons.Default.DirectionsCar),
                        Triple(1, "Techs", Icons.Default.Person),
                        Triple(2, "Chems", Icons.Default.Science),
                        Triple(3, "Stripe", Icons.Default.CreditCard)
                    )
                    tabs.forEach { (index, title, icon) ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = title,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // ==================== TAB 0: ROUTES & AI DISPATCH ====================
                // Live Technician Fleet GPS Tracking & Breadcrumbs Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (trackingState.isTracking) Color(0xFFF0FDF4) else MaterialTheme.colorScheme.surface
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
                                        color = if (trackingState.isTracking) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (trackingState.isTracking) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (trackingState.isTracking) "ACTIVE SHIFT" else "STANDBY",
                                        color = if (trackingState.isTracking) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Technician: ${trackingState.technicianName} • ${"%.2f".format(java.util.Locale.US, trackingState.totalDistanceMiles)} miles logged today",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = "Current GPS: ${"%.4f".format(java.util.Locale.US, trackingState.currentLat)}, ${"%.4f".format(java.util.Locale.US, trackingState.currentLng)} • Speed: ${trackingState.currentSpeedMph.toInt()} mph",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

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

                // AI Route Dispatch Copilot Card
                item {
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_ai_copilot_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AI Route Copilot",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "AI Routing & Dispatch Copilot",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Workload balancing, stop clustering & heat demand",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { viewModel.analyzeRouteWorkloadWithAi() },
                                    enabled = !isAnalyzingRoutes,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    if (isAnalyzingRoutes) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(15.dp), color = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Auditing...", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("AI Route Audit", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                FilledTonalButton(
                                    onClick = { viewModel.smartRebalanceRoutesWithAi() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("AI Rebalance", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            if (aiRouteAnalysis != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = aiRouteAnalysis ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(10.dp)
                                    )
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

                // Interactive Google Maps Route Scheduling Map (Markers + Optimized Pathing)
                item {
                    DailyRouteMapCard(
                        selectedDay = selectedDay,
                        stops = customersForSelectedDay,
                        allCustomers = allCustomers,
                        trackingState = trackingState,
                        onSelectCustomerProfile = { customer -> viewModel.openCustomerProfile(customer) },
                        onStartService = { customer -> viewModel.startServiceForCustomer(customer) },
                        onOptimizeRoute = { viewModel.optimizeRouteForDay(selectedDay, customersForSelectedDay) },
                        onMoveStopUp = { customer -> viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = true) },
                        onMoveStopDown = { customer -> viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = false) },
                        onReassignDay = { customer -> customerToReassign = customer },
                        schedulingTitle = "$selectedDay Route Schedule Map"
                    )
                }

                // Route Technician Assignment Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp)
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
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Button(
                                    onClick = { showAssignRouteTechDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Text("Assign Tech", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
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

                if (customersForSelectedDay.isEmpty()) {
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
                    itemsIndexed(customersForSelectedDay, key = { _, c -> c.id }) { index, customer ->
                        RouteStopAdminCard(
                            customer = customer,
                            stopNumber = index + 1,
                            isFirst = index == 0,
                            isLast = index == customersForSelectedDay.size - 1,
                            onMoveUp = {
                                if (index > 0) {
                                    val reordered = customersForSelectedDay.toMutableList()
                                    val temp = reordered[index]
                                    reordered[index] = reordered[index - 1]
                                    reordered[index - 1] = temp
                                    viewModel.reorderCustomerStops(selectedDay, reordered.map { it.id })
                                }
                            },
                            onMoveDown = {
                                if (index < customersForSelectedDay.size - 1) {
                                    val reordered = customersForSelectedDay.toMutableList()
                                    val temp = reordered[index]
                                    reordered[index] = reordered[index + 1]
                                    reordered[index + 1] = temp
                                    viewModel.reorderCustomerStops(selectedDay, reordered.map { it.id })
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
            } else if (selectedTab == 1) {
                // ==================== TAB 1: TECHNICIANS & PINS ====================
                item {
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
                                text = "Configured technician credentials & 4-digit PINs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = { showAddTechDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Tech", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                items(allTechnicians, key = { it.id }) { tech ->
                    TechnicianAdminCard(
                        technician = tech,
                        onEdit = { techToEdit = tech },
                        onChangePin = { techToChangePin = tech },
                        onDelete = { techToDelete = tech }
                    )
                }
            } else if (selectedTab == 2) {
                // ==================== TAB 2: CHEMICALS & REPORTS (ADMIN ONLY) ====================
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Chemical Inventory & Service Dosage Reports",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Admin authorized view of stock levels, dosage adjustments, and truck usage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                item {
                    ChemicalsScreen(viewModel = viewModel, modifier = Modifier.fillMaxWidth().height(650.dp))
                }
            } else {
                // ==================== TAB 3: STRIPE BILLING & PAYMENTS ====================
                item {
                    AdminStripeSection(
                        viewModel = viewModel,
                        allCustomers = allCustomers
                    )
                }
            }
        }

        // ==================== DIALOGS ====================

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
                            items(allTechnicians) { tech ->
                                Surface(
                                    onClick = {
                                        viewModel.assignTechnicianToRoute(selectedDay, tech.name)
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

        // Reassign Customer to Different Day Dialog
        if (customerToReassign != null) {
            val target = customerToReassign!!
            AlertDialog(
                onDismissRequest = { customerToReassign = null },
                title = { Text("Reassign ${target.name}", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Select new service route weekday:")
                        Spacer(modifier = Modifier.height(10.dp))
                        DAYS_OF_WEEK.forEach { day ->
                            val isCurrent = day.equals(target.serviceDayOfWeek, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.reassignCustomerDay(target.id, day)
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
                },
                confirmButton = {
                    TextButton(onClick = { customerToReassign = null }) {
                        Text("Cancel")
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

        // Change PIN Dialog
        if (techToChangePin != null) {
            val targetTech = techToChangePin!!
            var newPin by remember { mutableStateOf("") }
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
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.saveTechnician(targetTech.copy(pin = newPin))
                            techToChangePin = null
                        },
                        enabled = newPin.length == 4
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
        if (techToDelete != null) {
            val targetTech = techToDelete!!
            AlertDialog(
                onDismissRequest = { techToDelete = null },
                title = { Text("Delete Technician", fontWeight = FontWeight.Bold) },
                text = {
                    Text("Are you sure you want to remove ${targetTech.name} (${targetTech.truckNumber}) from the field team? This will unassign them from their routes.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteTechnician(targetTech)
                            techToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { techToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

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
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stopNumber.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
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
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.Person,
                        contentDescription = "View Profile",
                        tint = MaterialTheme.colorScheme.primary,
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
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${customer.poolType} • ${"%,d".format(customer.poolGallons)} gal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Tech: ${customer.assignedTechnician.ifBlank { "Robert Offenbacker" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onMoveUp,
                    enabled = !isFirst,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Move Up",
                        tint = if (!isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onMoveDown,
                    enabled = !isLast,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = "Move Down",
                        tint = if (!isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onReassignDay,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Reassign Day",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TechnicianAdminCard(
    technician: Technician,
    onEdit: () -> Unit,
    onChangePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPin by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (technician.isLead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (technician.isLead) Icons.Default.Star else Icons.Default.Person,
                                contentDescription = null,
                                tint = if (technician.isLead) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = technician.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (technician.isLead) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = Color(0xFFF5BD02),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "LEAD",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0B2562),
                                        fontSize = 9.sp,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${technician.truckNumber} • ${technician.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (!technician.isLead) {
                        FilledTonalIconButton(
                            onClick = onDelete,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            // PIN Code & Change Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Login PIN:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (showPin) technician.pin else "••••",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { showPin = !showPin },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle PIN",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onChangePin,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Change PIN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Assigned Route Days Pill Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Routes:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = technician.assignedDays.ifBlank { "Unassigned" },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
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
    var name by remember { mutableStateOf(technician?.name ?: "") }
    var pin by remember { mutableStateOf(technician?.pin ?: "1234") }
    var phone by remember { mutableStateOf(technician?.phone ?: "") }
    var email by remember { mutableStateOf(technician?.email ?: "") }
    var truckNumber by remember { mutableStateOf(technician?.truckNumber ?: "Truck #1") }
    var assignedDays by remember { mutableStateOf(technician?.assignedDays ?: "Monday,Wednesday,Friday") }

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
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin = it },
                        label = { Text("4-Digit Mobile Login PIN *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = (technician ?: Technician(
                        id = "tech_${UUID.randomUUID().toString().take(6)}",
                        name = name,
                        pin = pin,
                        phone = phone,
                        email = email,
                        truckNumber = truckNumber,
                        assignedDays = assignedDays,
                        isActive = true,
                        isLead = false
                    )).copy(
                        name = name,
                        pin = pin,
                        phone = phone,
                        email = email,
                        truckNumber = truckNumber,
                        assignedDays = assignedDays
                    )
                    onSave(updated)
                },
                enabled = name.isNotBlank() && pin.length == 4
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
        mutableStateOf(stripeConfig?.stripeAccountId ?: "acct_1N9PoolPro789")
    }
    var publishableKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.publishableKey ?: "pk_live_51MzPoolCleaningLiveSec99")
    }
    var secretKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.secretKey ?: "sk_live_51MzPoolCleaningSecretKey")
    }
    var isLiveMode by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.isLiveMode ?: true)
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

                // Balance & Payout Metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Available Balance", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text("$3,845.00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Next In-Transit Payout", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text("$1,240.00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Deposit Account: Business Checking (Chase Bank ...4485) • Daily Auto-Payouts",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f)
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
                        Text("Auto-Invoice on Service Completion", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Automatically generate customer invoice when technician completes pool report", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Rainbow Pools - Service Invoice Payment")
                                            putExtra(Intent.EXTRA_TEXT, "Here is your secure Stripe payment link for pool service: ${generatedPayLink}")
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Payment Link"))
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
                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://dashboard.stripe.com/dashboard"))
                            context.startActivity(browserIntent)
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
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(inv.customerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(inv.invoiceNumber, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("$${inv.amount.toInt()}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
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
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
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
