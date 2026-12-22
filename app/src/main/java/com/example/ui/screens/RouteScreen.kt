package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WaterDrop
import com.example.ui.components.SmsAlertComposerDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Customer
import com.example.ui.MainViewModel

import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.widget.Toast
import com.example.data.model.RouteStopCompletionStatus
import com.example.data.model.WeeklyProgressCalculator
import com.example.data.model.WorkOrder
import com.example.service.RouteTrackingService
import com.example.ui.NavigationDestination
import com.example.ui.components.AssignedRepairsQuickBanner
import com.example.ui.components.RepairServiceReportDialog
import com.example.ui.components.SkipStopDialog
import com.example.util.FieldTechWorkflowHelper
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.style.TextDecoration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val routeStopTimeFormat = ThreadLocal.withInitial {
    SimpleDateFormat("EEE h:mm a", Locale.US)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteScreen(
    viewModel: MainViewModel,
    onStartService: (Customer) -> Unit,
    hasAdminAccess: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedDay by viewModel.selectedDay.collectAsState()
    val scopedCustomers by viewModel.visibleCustomers.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val allRouteStops by viewModel.allRouteStops.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val routeTechFilter by viewModel.routeTechFilter.collectAsState()
    val optimizationResult by viewModel.optimizedRouteResult.collectAsState()
    val isOptimizing by viewModel.isOptimizing.collectAsState()
    val aiRouteWeatherAnalysis by viewModel.aiRouteWeatherAnalysis.collectAsState()
    val routeWeatherAiState by viewModel.routeWeatherAiState.collectAsState()
    val isAnalyzingRouteWeather by viewModel.isAnalyzingRouteWeather.collectAsState()
    val visibleWorkOrders by viewModel.visibleWorkOrders.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val dispatchSyncState by viewModel.dispatchSyncState.collectAsState()
    val dispatchConflicts by viewModel.dispatchConflicts.collectAsState()
    val activeTenantId by viewModel.activeTenantId.collectAsState()
    val activeTenantConflicts = remember(dispatchConflicts, activeTenantId) {
        dispatchConflicts.filter {
            it.operation.tenantId.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID } == activeTenantId
        }
    }
    var previewingConflict by remember { mutableStateOf<com.example.data.repository.DispatchConflictRecord?>(null) }
    val trackingState by RouteTrackingService.trackingState.collectAsState()
    val activeStartPoint by viewModel.activeRouteStartPoint.collectAsState()
    var showAddStopDialog by remember { mutableStateOf(false) }
    var activeRepairForReport by remember { mutableStateOf<WorkOrder?>(null) }
    var smsStopCustomer by remember { mutableStateOf<Customer?>(null) }
    var skipStopCustomer by remember { mutableStateOf<Customer?>(null) }
    var showRouteSmsDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val activeBrandName = com.example.ui.theme.LocalCompanyBranding.current.companyName.ifBlank { "Rainbow Pools" }

    val daysOfWeek = remember {
        listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    }

    // All active stops on selected day (within tech visibility scope)
    val allDayCustomers = scopedCustomers
        .filter {
            it.isActive && WeeklyProgressCalculator.matchesDay(it.serviceDayOfWeek, selectedDay)
        }
        .sortedWith(
            compareBy<Customer>(
                { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                { it.name.lowercase() },
                { it.id }
            )
        )

    // Filter by selected technician when Lead/Admin inspects a specific technician's route
    val dayCustomers = if (hasAdminAccess && routeTechFilter != "ALL") {
        allDayCustomers.filter {
            WeeklyProgressCalculator.matchesTechnician(it.assignedTechnician, routeTechFilter)
        }
    } else {
        allDayCustomers
    }

    val displayCustomers = dayCustomers

    val completionByCustomerId = remember(scopedCustomers, selectedDay, allRouteStops, allReports) {
        scopedCustomers.associate { cust ->
            cust.id to WeeklyProgressCalculator.evaluateStopCompletion(
                customer = cust,
                dayOfWeek = cust.serviceDayOfWeek.ifBlank { selectedDay },
                allRouteStops = allRouteStops,
                allReports = allReports
            )
        }
    }

    val dayChipCounts = remember(scopedCustomers, hasAdminAccess, routeTechFilter, completionByCustomerId) {
        daysOfWeek.associateWith { day ->
            val stopsForDay = scopedCustomers.filter {
                it.isActive &&
                    WeeklyProgressCalculator.matchesDay(it.serviceDayOfWeek, day) &&
                    (!hasAdminAccess || routeTechFilter == "ALL" || WeeklyProgressCalculator.matchesTechnician(it.assignedTechnician, routeTechFilter))
            }
            stopsForDay.size to stopsForDay.count { completionByCustomerId[it.id]?.isCheckedOff == true }
        }
    }
    val todayDayName = remember { MainViewModel.getTodayDayOfWeek().trim() }

    val checkedOffCount = remember(displayCustomers, completionByCustomerId) {
        displayCustomers.count { completionByCustomerId[it.id]?.isCheckedOff == true }
    }
    val completionFraction = if (displayCustomers.isNotEmpty()) {
        checkedOffCount.toFloat() / displayCustomers.size.toFloat()
    } else 0f

    val nextUncheckedStopEntry = remember(displayCustomers, completionByCustomerId) {
        displayCustomers.mapIndexedNotNull { idx, cust ->
            val status = completionByCustomerId[cust.id]
            if (status?.isCheckedOff == true || status?.isSkipped == true) null else (idx + 1) to cust
        }.firstOrNull()
    }

    val filteredStopEntries = remember(displayCustomers) {
        displayCustomers.mapIndexed { idx, cust -> (idx + 1) to cust }
    }

    val launchNavigationForCustomer: (Customer) -> Unit = { customer ->
        val navDest = customer.address.trim().ifBlank { "${customer.latitude},${customer.longitude}" }
        val encodedDest = Uri.encode(navDest)
        val gmmIntentUri = Uri.parse("google.navigation:q=$encodedDest")
        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
        mapIntent.setPackage("com.google.android.apps.maps")
        try {
            context.startActivity(mapIntent)
        } catch (_: Exception) {
            try {
                val fallbackUri = Uri.parse("geo:0,0?q=$encodedDest")
                context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
            } catch (_: Exception) {
                try {
                    val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encodedDest")
                    context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                } catch (_: Exception) {
                }
            }
        }
    }

    val savedMiles = optimizationResult?.savingsDistanceMiles ?: 0.0

    LaunchedEffect(routeWeatherAiState) {
        if (routeWeatherAiState !is MainViewModel.RouteWeatherAiState.Idle) {
            val targetIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIdx)
        }
    }

    var showDayPickerMenu by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().testTag("route_screen_lazy_column"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {

        // Per-Technician Route Filter & Checked-Off Status Row (for Lead / Admin)
        if (hasAdminAccess && allTechnicians.isNotEmpty()) {
            item {
                val activeTechs = remember(allTechnicians) { allTechnicians.filter { it.isActive } }
                val allDayDone = remember(allDayCustomers, completionByCustomerId) {
                    allDayCustomers.count { completionByCustomerId[it.id]?.isCheckedOff == true }
                }
                val techProgressById = remember(activeTechs, allDayCustomers, completionByCustomerId) {
                    activeTechs.associate { tech ->
                        var total = 0
                        var done = 0
                        for (c in allDayCustomers) {
                            if (WeeklyProgressCalculator.matchesTechnician(c.assignedTechnician, tech.name)) {
                                total++
                                if (completionByCustomerId[c.id]?.isCheckedOff == true) done++
                            }
                        }
                        tech.id to (done to total)
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("route_tech_filter_row")
                ) {
                    item(key = "all_techs") {
                        FilterChip(
                            selected = routeTechFilter == "ALL",
                            onClick = { viewModel.setRouteTechFilter("ALL") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (allDayCustomers.isNotEmpty() && allDayDone == allDayCustomers.size) Icons.Default.CheckCircle else Icons.Default.Badge,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "All Techs ($allDayDone/${allDayCustomers.size} ✓)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier.testTag("route_tech_chip_ALL")
                        )
                    }
                    items(activeTechs, key = { it.id }) { tech ->
                        val (techDone, techTotal) = techProgressById[tech.id] ?: (0 to 0)
                        val firstName = tech.name.split(" ").firstOrNull() ?: tech.name
                        val isSelected = routeTechFilter.equals(tech.name, ignoreCase = true)
                        val allTechStopsDone = techTotal > 0 && techDone == techTotal
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setRouteTechFilter(tech.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (allTechStopsDone) Icons.Default.CheckCircle else Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (allTechStopsDone) Color(0xFF15803D) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "$firstName ($techDone/$techTotal ✓)",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected || allTechStopsDone) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("route_tech_chip_${tech.id}")
                        )
                    }
                }
            }
        }

        // Ultra-Compact Daily Route Stops Header (Daily stops appear immediately below)
        item {
            val isViewingToday = selectedDay.trim().equals(MainViewModel.getTodayDayOfWeek().trim(), ignoreCase = true)
            val activeTechBannerLabel = when {
                !hasAdminAccess -> currentTech.name
                routeTechFilter != "ALL" -> routeTechFilter
                else -> "All Technicians"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_route_stops_header")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDayPickerMenu = true }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                                .testTag("route_day_picker_trigger")
                        ) {
                            Surface(
                                onClick = { showDayPickerMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .testTag("route_day_calendar_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = "Choose route day",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = "$selectedDay Stops",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Open day selector",
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                            if (isViewingToday) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.testTag("route_today_badge")
                                ) {
                                    Text(
                                        text = "TODAY",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (trackingState.isTracking) {
                                Surface(
                                    color = if (isDark) Color(0xFF064E3B) else Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "GPS LIVE",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 9.sp,
                                        color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF15803D),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showDayPickerMenu,
                            onDismissRequest = { showDayPickerMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("route_day_picker_menu")
                        ) {
                            daysOfWeek.forEach { day ->
                                val isSelected = day.trim().equals(selectedDay.trim(), ignoreCase = true)
                                val isToday = day.trim().equals(todayDayName, ignoreCase = true)
                                val (stopCount, doneForDay) = dayChipCounts[day] ?: (0 to 0)
                                val allDayCompleted = stopCount > 0 && doneForDay == stopCount
                                DropdownMenuItem(
                                    modifier = Modifier
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else Color.Transparent
                                        )
                                        .testTag("day_chip_$day"),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = when {
                                                allDayCompleted -> Icons.Default.CheckCircle
                                                isToday -> Icons.Default.CalendarToday
                                                else -> Icons.Default.CalendarMonth
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                allDayCompleted -> Color(0xFF15803D)
                                                isSelected || isToday -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = day,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isToday) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "TODAY",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(
                                                text = when {
                                                    stopCount == 0 -> "0 stops"
                                                    doneForDay > 0 -> "$doneForDay/$stopCount ✓"
                                                    else -> "$stopCount ${if (stopCount == 1) "stop" else "stops"}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (doneForDay > 0 || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (allDayCompleted) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        viewModel.setSelectedDay(day)
                                        showDayPickerMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (!isViewingToday) {
                        FilledTonalButton(
                            onClick = { viewModel.resetSelectedDayToToday() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Go to Today", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    } else {
                        Text(
                            text = "$checkedOffCount/${displayCustomers.size} Checked Off",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (displayCustomers.isNotEmpty() && checkedOffCount == displayCustomers.size) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("route_checked_off_summary")
                        )
                    }
                }

                if (!isViewingToday) {
                    Text(
                        text = "$activeTechBannerLabel • $checkedOffCount of ${displayCustomers.size} Checked Off",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (displayCustomers.isNotEmpty() && checkedOffCount == displayCustomers.size) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("route_checked_off_summary")
                    )
                }

                if (displayCustomers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { completionFraction },
                        color = if (checkedOffCount == displayCustomers.size) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .testTag("route_checked_off_progress")
                    )

                    // Slim Next-Stop Quick-Launch Bar for zero-friction field navigation
                    if (nextUncheckedStopEntry != null) {
                        val (nextNum, nextCust) = nextUncheckedStopEntry
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) Color(0xFF0B2948) else Color(0xFFEFF6FF),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.45f else 0.30f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("route_next_up_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.openCustomerProfile(nextCust) }
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text(
                                            text = "NEXT #$nextNum",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = nextCust.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = nextCust.address,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = { launchNavigationForCustomer(nextCust) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("route_next_up_nav_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Navigation,
                                            contentDescription = "Navigate to next stop",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Go", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Button(
                                        onClick = { onStartService(nextCust) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("route_next_up_start_btn")
                                    ) {
                                        Text("Start", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily Route Stops List FIRST (immediately visible for field techs)
        if (displayCustomers.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (!hasAdminAccess && scopedCustomers.isEmpty()) {
                                "No accounts assigned to ${currentTech.name}"
                            } else {
                                "No pool stops on $selectedDay"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                hasAdminAccess -> "Assign accounts to this day or restore sample stops below."
                                scopedCustomers.isEmpty() -> "No pool accounts are currently assigned to you. Contact an Admin to assign your route stops."
                                else -> "No pool stops are scheduled for you on $selectedDay."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasAdminAccess) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { showAddStopDialog = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("route_assign_pool_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Assign Pool", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.resetToSampleData() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("route_load_stops_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Load Stops", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else if (!selectedDay.trim().equals(MainViewModel.getTodayDayOfWeek().trim(), ignoreCase = true)) {
                            Spacer(modifier = Modifier.height(12.dp))
                            FilledTonalButton(
                                onClick = { viewModel.resetSelectedDayToToday() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Go to Today's Route", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = filteredStopEntries,
                key = { (_, customer) -> customer.id },
                contentType = { "route_stop" }
            ) { (stopNum, customer) ->
                val stopStatus = completionByCustomerId[customer.id]
                    ?: RouteStopCompletionStatus(isCheckedOff = false)
                RouteStopCard(
                    stopNumber = stopNum,
                    customer = customer,
                    hasAdminAccess = hasAdminAccess,
                    completionStatus = stopStatus,
                    onToggleCheckedOff = {
                        viewModel.toggleRouteStopCheckedOff(customer, selectedDay)
                    },
                    onCardClick = {
                        viewModel.openCustomerProfile(customer)
                    },
                    onNavigate = {
                        launchNavigationForCustomer(customer)
                    },
                    onStartService = {
                        onStartService(customer)
                    },
                    onSendReminder = {
                        viewModel.sendTestAppointmentReminder(customer)
                    },
                    onSendSms = {
                        smsStopCustomer = customer
                    },
                    onSkipStop = {
                        skipStopCustomer = customer
                    },
                    onUndoSkip = {
                        viewModel.undoSkipRouteStop(customer, selectedDay)
                    },
                    onLogWaterChemistry = {
                        viewModel.openWaterChemistryForCustomer(customer)
                    },
                    modifier = Modifier.testTag("stop_card_${customer.id}")
                )
            }
        }

        // Assigned Repairs / Work Orders (below daily stops so stops stay front-and-center)
        val routeWorkOrders = visibleWorkOrders.filter {
            val st = it.status.trim().uppercase()
            st != "ARCHIVED" && st != "CANCELLED"
        }
        if (routeWorkOrders.isNotEmpty()) {
            item {
                AssignedRepairsQuickBanner(
                    workOrders = routeWorkOrders,
                    onOpenRepairReport = { wo -> activeRepairForReport = wo },
                    onQuickStartWorkOrder = { wo ->
                        viewModel.startAssignedWorkOrder(wo)
                    }
                )
            }
        }

        // Streamlined Route Actions & Tools Card (below stops; Distance & Drive Time removed to reduce clutter)
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("route_metrics_card")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    val avgPoolLabel = if (displayCustomers.isNotEmpty()) {
                        val avgK = displayCustomers.map { it.poolGallons }.average() / 1000.0
                        String.format(java.util.Locale.US, "%.1fk gal avg", avgK)
                    } else {
                        null
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Route Tools",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasAdminAccess && avgPoolLabel != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WaterDrop,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = avgPoolLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (savedMiles > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE),
                                    modifier = Modifier.testTag("route_savings_badge")
                                ) {
                                    Text(
                                        text = "Optimized",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (hasAdminAccess) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = null,
                                tint = if (activeStartPoint.isCustomHome) Color(0xFF0D9488) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Start: ${activeStartPoint.label} (${activeStartPoint.address})",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = if (activeStartPoint.isCustomHome) Color(0xFF0F766E) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("route_start_point_label")
                            )
                        }
                    }

                    if (displayCustomers.isNotEmpty()) {
                        val liveSchedule = remember(
                            displayCustomers,
                            activeStartPoint.lat,
                            activeStartPoint.lon,
                            allRouteStops,
                            allReports,
                            selectedDay
                        ) {
                            val completedIds = displayCustomers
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
                            com.example.util.RouteOptimizer.optimizeRoute(
                                startLat = activeStartPoint.lat,
                                startLon = activeStartPoint.lon,
                                stops = displayCustomers,
                                completedCustomerIds = completedIds,
                                historicalReports = allReports
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().testTag("route_schedule_breakdown_strip")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${"%.1f".format(java.util.Locale.US, liveSchedule.totalDistanceMiles)} road mi • Drive ${liveSchedule.drivingMinutes}m • Traffic +${liveSchedule.trafficDelayMinutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Est. EOD ${liveSchedule.estimatedEndOfDayTimeFormatted}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (liveSchedule.exceedsWorkingHours) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Service ${liveSchedule.serviceMinutes / 60}h ${liveSchedule.serviceMinutes % 60}m (Std ${liveSchedule.standardServiceMinutes}m → Learned ${liveSchedule.learnedServiceMinutes}m) • Breaks ${liveSchedule.breakMinutes}m • Return ${"%.1f".format(java.util.Locale.US, liveSchedule.returnToDepotDistanceMiles)} mi (${liveSchedule.returnToDepotDriveMinutes}m)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${liveSchedule.routingSource.label} • Sync: ${dispatchSyncState.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Medium,
                                        color = when (dispatchSyncState) {
                                            com.example.data.repository.DispatchSyncState.CONFLICT_DETECTED -> Color(0xFFDC2626)
                                            com.example.data.repository.DispatchSyncState.CLOUD_PENDING -> Color(0xFFD97706)
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.testTag("route_dispatch_sync_state_label")
                                    )
                                    if (liveSchedule.preservedCompletedStopCount > 0) {
                                        Text(
                                            text = "${liveSchedule.preservedCompletedStopCount} completed locked",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                if (liveSchedule.invalidCoordinateCount > 0) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Needs Address Verification (${liveSchedule.invalidCoordinateCount} stop) • Incomplete ETA (+${liveSchedule.invalidCoordinateCount * 15}m buffer)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706),
                                        modifier = Modifier.testTag("route_needs_address_verification_badge")
                                    )
                                }
                                if (activeTenantConflicts.isNotEmpty()) {
                                    val firstConflict = activeTenantConflicts.first()
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("route_conflict_recovery_banner")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Route Edit Conflict (${activeTenantConflicts.size}) • ${firstConflict.operation.dayOfWeek} • Rev ${firstConflict.operation.expectedRevision} → ${firstConflict.remoteRevision}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Text(
                                                text = "Your offline reorder (${firstConflict.operation.orderedCustomerIds.size} stops) was preserved safely so nothing is lost.",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                TextButton(
                                                    onClick = { previewingConflict = firstConflict },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("route_conflict_preview_btn")
                                                ) {
                                                    Text("Preview", fontWeight = FontWeight.Bold)
                                                }
                                                TextButton(
                                                    onClick = { viewModel.dismissDispatchConflict(firstConflict.operation.operationId) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("route_conflict_keep_cloud_btn")
                                                ) {
                                                    Text("Keep Cloud")
                                                }
                                                Button(
                                                    onClick = { viewModel.retryDispatchConflictWithLatest(firstConflict.operation.operationId) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("route_conflict_reapply_btn")
                                                ) {
                                                    Text("Re-Apply Mine", maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                    previewingConflict?.let { conflict ->
                                        val customersById = remember(scopedCustomers) { scopedCustomers.associateBy { it.id } }
                                        AlertDialog(
                                            onDismissRequest = { previewingConflict = null },
                                            title = { Text("Saved Offline Stop Order") },
                                            text = {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = "${conflict.operation.dayOfWeek} • ${conflict.operation.technicianName.ifBlank { "All Techs" }} • Cloud Rev ${conflict.remoteRevision}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    conflict.operation.orderedCustomerIds.take(15).forEachIndexed { idx, cid ->
                                                        val label = customersById[cid]?.name ?: cid
                                                        Text(
                                                            text = "${idx + 1}. $label",
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                    if (conflict.operation.orderedCustomerIds.size > 15) {
                                                        Text(
                                                            text = "+ ${conflict.operation.orderedCustomerIds.size - 15} more stops",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            },
                                            confirmButton = {
                                                Button(onClick = {
                                                    previewingConflict = null
                                                    viewModel.retryDispatchConflictWithLatest(conflict.operation.operationId)
                                                }) { Text("Re-Apply Mine") }
                                            },
                                            dismissButton = {
                                                TextButton(onClick = { previewingConflict = null }) { Text("Close") }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        val preFlight = remember(displayCustomers, completionByCustomerId, allReports, visibleWorkOrders) {
                            val doneIds = displayCustomers
                                .filter { completionByCustomerId[it.id]?.isCheckedOff == true }
                                .map { it.id }
                                .toSet()
                            com.example.util.PoolHealthEngine.buildRoutePreFlightSummary(
                                dayCustomers = displayCustomers,
                                completedCustomerIds = doneIds,
                                allReports = allReports,
                                activeWorkOrders = visibleWorkOrders
                            )
                        }
                        var preFlightExpanded by remember(selectedDay) { mutableStateOf(false) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            onClick = { preFlightExpanded = !preFlightExpanded },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDark) Color(0xFF0A243E) else Color(0xFFF0F9FF),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth().testTag("route_preflight_card")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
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
                                            imageVector = Icons.Default.Science,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Truck Loadout: ~${preFlight.estimatedChlorineGallons}g Cl • ~${preFlight.estimatedAcidGallons}g Acid • ${preFlight.estimatedTabsCount} tabs",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = if (preFlightExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Toggle Pre-Flight details",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                AnimatedVisibility(visible = preFlightExpanded) {
                                    Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Morning Pre-Flight (${selectedDay}): ${"%,d".format(preFlight.totalGallons)} total gal • +15% UV heat buffer included",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Text(
                                                    text = "Gates Ready: ${preFlight.gateReadyCount}/${preFlight.totalStops}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (preFlight.petWarningCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFFEF3C7)
                                                ) {
                                                    Text(
                                                        text = "Pet Alerts: ${preFlight.petWarningCount}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF92400E),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (preFlight.openRepairsOnRouteCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFE0E7FF)
                                                ) {
                                                    Text(
                                                        text = "Open Repairs: ${preFlight.openRepairsOnRouteCount}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF3730A3),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (preFlight.attentionPoolsCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFFEE2E2)
                                                ) {
                                                    Text(
                                                        text = "Chem Alert Pools: ${preFlight.attentionPoolsCount}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF991B1B),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Row 1: Primary Route Actions (Optimize + Open Map)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.optimizeRouteNow() },
                            enabled = !isOptimizing && displayCustomers.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gps_optimize_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isOptimizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Optimizing...", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AltRoute,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Optimize", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }

                        FilledTonalButton(
                            onClick = { viewModel.navigateTo(NavigationDestination.MAPS) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_maps_section_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Map", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    // Row 2 (Admin): AI Weather & Evap + Schedule Alert
                    if (hasAdminAccess) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.analyzeRouteWeatherWithAi(selectedDay) },
                                enabled = !isAnalyzingRouteWeather,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ai_weather_evap_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isAnalyzingRouteWeather) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Analyzing...", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("AI Evap", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }

                            FilledTonalButton(
                                onClick = { showRouteSmsDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedule_alert_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sms,
                                    contentDescription = "Send Route SMS Alert",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SMS Route", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Gemini AI Route Weather & Evaporation Card (Loading, Streaming, Success, or Error)
        val activeAiState = routeWeatherAiState
        if (activeAiState !is MainViewModel.RouteWeatherAiState.Idle || aiRouteWeatherAnalysis != null) {
            item {
                val isErrorState = activeAiState is MainViewModel.RouteWeatherAiState.Error
                val isDark = com.example.ui.theme.LocalIsDarkTheme.current
                val cardBg = when {
                    isErrorState && isDark -> Color(0xFF450A0A)
                    isErrorState -> Color(0xFFFEF2F2)
                    isDark -> Color(0xFF052E16)
                    else -> Color(0xFFF0FDF4)
                }
                val cardBorder = if (isErrorState) Color(0xFFEF4444) else Color(0xFF22C55E)
                val accentColor = when {
                    isErrorState && isDark -> Color(0xFFFCA5A5)
                    isErrorState -> Color(0xFF991B1B)
                    isDark -> Color(0xFF86EFAC)
                    else -> Color(0xFF14532D)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth().testTag("ai_route_weather_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                    imageVector = if (isErrorState) Icons.Default.ErrorOutline else Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isErrorState) Color(0xFFDC2626) else Color(0xFF16A34A),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (activeAiState) {
                                        is MainViewModel.RouteWeatherAiState.Loading -> "Analyzing $selectedDay Heat & Evap..."
                                        is MainViewModel.RouteWeatherAiState.Streaming -> "Gemini AI Route Evap (Streaming...)"
                                        is MainViewModel.RouteWeatherAiState.Error -> "AI Evap Analysis Error"
                                        else -> "Gemini AI Route Evap & Heat Advisory"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                            }
                            IconButton(
                                onClick = { viewModel.clearRouteWeatherAnalysis() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        when (activeAiState) {
                            is MainViewModel.RouteWeatherAiState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = accentColor
                                    )
                                    Text(
                                        text = "Calculating UV chlorine demand & truck chemical load for ${activeAiState.stopCount} stops...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accentColor
                                    )
                                }
                            }
                            is MainViewModel.RouteWeatherAiState.Error -> {
                                Text(
                                    text = activeAiState.message,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = accentColor,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { viewModel.analyzeRouteWeatherWithAi(selectedDay) },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, cardBorder),
                                    modifier = Modifier.testTag("retry_ai_evap_button")
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", color = accentColor, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                val displayText = when (activeAiState) {
                                    is MainViewModel.RouteWeatherAiState.Streaming -> activeAiState.text
                                    is MainViewModel.RouteWeatherAiState.Success -> activeAiState.text
                                    else -> aiRouteWeatherAnalysis.orEmpty()
                                }
                                Text(
                                    text = displayText,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = accentColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (hasAdminAccess && showAddStopDialog) {
        val availableCustomers = scopedCustomers
        AlertDialog(
            onDismissRequest = { showAddStopDialog = false },
            title = {
                Text("Assign Pool to $selectedDay Route", fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        text = "Select a pool customer to add to the $selectedDay schedule:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (availableCustomers.isEmpty()) {
                        Text("No customers found in database. Tap 'Load Stops' to seed accounts.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            items(availableCustomers, key = { it.id }) { cust ->
                                Surface(
                                    onClick = {
                                        viewModel.reassignCustomerDay(cust.id, selectedDay)
                                        showAddStopDialog = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (cust.serviceDayOfWeek.equals(selectedDay, ignoreCase = true)) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cust.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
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
                TextButton(onClick = { showAddStopDialog = false }) {
                    Text("Close")
                }
            }
        )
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

    if (smsStopCustomer != null || showRouteSmsDialog) {
        val target = smsStopCustomer
        SmsAlertComposerDialog(
            initialRecipientName = target?.name.orEmpty(),
            initialRecipientPhone = target?.phone.orEmpty(),
            initialAudience = "customer",
            initialDayOfWeek = target?.serviceDayOfWeek?.ifBlank { selectedDay } ?: selectedDay,
            initialAddress = target?.address.orEmpty(),
            customers = scopedCustomers,
            technicians = allTechnicians.filter { it.isActive },
            allowBulkModes = hasAdminAccess && target == null,
            onDismiss = {
                smsStopCustomer = null
                showRouteSmsDialog = false
            }
        )
    }

    skipStopCustomer?.let { targetCustomer ->
        SkipStopDialog(
            customer = targetCustomer,
            onDismiss = { skipStopCustomer = null },
            onConfirmSkip = { reason, note, photoUri, sendCustomerSms ->
                viewModel.skipRouteStop(
                    customer = targetCustomer,
                    dayOfWeek = selectedDay,
                    reason = reason,
                    note = note,
                    photoUri = photoUri
                )
                if (sendCustomerSms && targetCustomer.phone.isNotBlank()) {
                    val smsBody = FieldTechWorkflowHelper.buildSkipStopSmsBody(
                        customerName = targetCustomer.name,
                        reason = reason,
                        note = note,
                        companyName = activeBrandName
                    )
                    com.example.util.IntentSafety.safeSendSmsWithBody(
                        context = context,
                        rawPhone = targetCustomer.phone,
                        body = smsBody
                    )
                }
                skipStopCustomer = null
            }
        )
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteStopCard(
    stopNumber: Int,
    customer: Customer,
    hasAdminAccess: Boolean = false,
    completionStatus: RouteStopCompletionStatus = RouteStopCompletionStatus(isCheckedOff = false),
    onToggleCheckedOff: () -> Unit = {},
    onNavigate: () -> Unit,
    onStartService: () -> Unit,
    onSendReminder: () -> Unit,
    onSendSms: () -> Unit = {},
    onSkipStop: () -> Unit = {},
    onUndoSkip: () -> Unit = {},
    onLogWaterChemistry: () -> Unit = {},
    onCardClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val visualTheme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons, isDark, themeMode) {
        getCustomerVisualTheme(customer, isDark, themeMode)
    }
    val isCheckedOff = completionStatus.isCheckedOff
    val isSkipped = completionStatus.isSkipped && !isCheckedOff
    val completedAccent = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val completedText = if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46)
    val completedBg = if (isDark) Color(0xFF064E3B).copy(alpha = 0.50f) else Color(0xFFECFDF5)
    val skippedAccent = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val skippedText = if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
    val skippedBg = if (isDark) Color(0xFF451A03).copy(alpha = 0.65f) else Color(0xFFFEF3C7)
    val primaryActionColor = when {
        isCheckedOff -> completedAccent
        themeMode == com.example.ui.theme.AppThemeMode.SUN_GLARE -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF0284C7)
    }

    val cardBorderColor = when {
        isCheckedOff -> completedAccent.copy(alpha = 0.65f)
        isSkipped -> skippedAccent.copy(alpha = 0.75f)
        themeMode == com.example.ui.theme.AppThemeMode.SUN_GLARE -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.7f)
    }

    ElevatedCard(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = when {
                isCheckedOff -> if (isDark) Color(0xFF0A201A) else Color(0xFFF3FDF8)
                isSkipped -> if (isDark) Color(0xFF241505) else Color(0xFFFFFBEB)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isCheckedOff) 0.5.dp else 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (themeMode == com.example.ui.theme.AppThemeMode.SUN_GLARE) 1.5.dp else 1.dp,
                color = cardBorderColor,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("route_stop_card_${customer.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Slim top accent bar to separate adjacent stops cleanly
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        when {
                            isCheckedOff -> completedAccent
                            isSkipped -> skippedAccent
                            else -> visualTheme.primaryColor
                        }
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // 1. Compact Header Row (Stop # + Name/Address + Done/Check Toggle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCardClick() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onToggleCheckedOff,
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isCheckedOff -> completedAccent
                            isSkipped -> skippedAccent
                            else -> visualTheme.lightContainer
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("stop_number_check_${customer.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                isCheckedOff -> {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Checked Off",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                isSkipped -> {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Skipped Stop",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "#$stopNumber",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = visualTheme.onContainer,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                lineHeight = 16.sp,
                                textDecoration = if (isCheckedOff) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (isCheckedOff) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = customer.address,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        onClick = onToggleCheckedOff,
                        shape = RoundedCornerShape(999.dp),
                        color = if (isCheckedOff) completedBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(
                            1.dp,
                            if (isCheckedOff) completedAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_stop_checked_${customer.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = if (isCheckedOff) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (isCheckedOff) "Checked Off — tap to undo" else "Mark stop checked off",
                                tint = if (isCheckedOff) completedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCheckedOff) "Done" else "Check",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (isCheckedOff) completedText else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 2. Single Slim Metadata Strip (Checked-Off / Skipped Status + Gate Code + Pet Warning combined)
                if (isCheckedOff || isSkipped || customer.gateCode.isNotBlank() || customer.petWarning.isNotBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSkipped) {
                            val skipReasonLabel = completionStatus.skipReason.ifBlank { "Unable to Service" }
                            val skipTimeLabel = remember(completionStatus.skippedAtMillis) {
                                completionStatus.skippedAtMillis?.let { ts ->
                                    routeStopTimeFormat.get()?.format(Date(ts))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = skippedBg,
                                border = BorderStroke(1.dp, skippedAccent.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("stop_skipped_banner_${customer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = null,
                                        tint = skippedAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = buildString {
                                            append("Skipped: $skipReasonLabel")
                                            if (!skipTimeLabel.isNullOrBlank()) append(" • $skipTimeLabel")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = skippedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (completionStatus.skipPhotoUri.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = "Proof photo attached",
                                            tint = skippedAccent,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = onUndoSkip,
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("undo_skip_pill_${customer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Undo,
                                        contentDescription = "Undo skip",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Undo Skip",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (isCheckedOff) {
                            val timeLabel = remember(completionStatus.completedAtMillis) {
                                completionStatus.completedAtMillis?.let { ts ->
                                    routeStopTimeFormat.get()?.format(Date(ts))
                                } ?: "Done"
                            }
                            val techFirst = completionStatus.completedByTech
                                .ifBlank { customer.assignedTechnician }
                                .split(" ")
                                .firstOrNull()
                                .orEmpty()
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = completedBg,
                                modifier = Modifier.testTag("stop_checked_off_banner_${customer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = completedAccent,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (techFirst.isNotBlank()) "$timeLabel • $techFirst" else timeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = completedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (customer.gateCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (isDark) Color(0xFF451A03) else Color(0xFFFEF3C7)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(10.dp),
                                        tint = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Gate: ${customer.gateCode}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (customer.petWarning.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (isDark) Color(0xFF431407) else Color(0xFFFFF3E0)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Pets,
                                        contentDescription = "Pet warning",
                                        tint = if (isDark) Color(0xFFFB923C) else Color(0xFFE65100),
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = customer.petWarning,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFFBF360C),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Wet-Hands Ergonomic Action Row (44dp–48dp minimum touch targets for bright-sun poolside use)
                Spacer(modifier = Modifier.height(7.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onStartService,
                        colors = ButtonDefaults.buttonColors(containerColor = primaryActionColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("start_service_button_${customer.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isCheckedOff) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Assignment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isCheckedOff) "Serviced ✓" else "Service Pool",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = onNavigate,
                        modifier = Modifier
                            .height(44.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("navigate_button_${customer.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = "Navigate",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Nav",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (!isCheckedOff) {
                        Surface(
                            onClick = if (isSkipped) onUndoSkip else onSkipStop,
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSkipped) skippedBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                if (isSkipped) skippedAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("skip_stop_button_${customer.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSkipped) Icons.Default.Undo else Icons.Default.SkipNext,
                                    contentDescription = if (isSkipped) "Undo Skip Stop" else "Skip Stop — Unable to Service",
                                    tint = if (isSkipped) skippedText else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onSendSms,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("text_customer_button_${customer.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Sms,
                                contentDescription = "Text Customer",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                if (hasAdminAccess) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onCardClick,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("profile_button_${customer.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Customer Profile",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Profile",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                com.example.util.IntentSafety.safeDialPhone(context, customer.phone)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("call_customer_button_${customer.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = "Call Customer",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Call",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = onSendReminder,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("send_reminder_button_${customer.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Send Route Alert",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Alert",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
