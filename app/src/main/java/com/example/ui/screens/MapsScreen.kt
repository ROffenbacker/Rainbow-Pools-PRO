package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.core.content.ContextCompat
import com.example.data.model.Customer
import com.example.data.model.WeeklyProgressCalculator
import com.example.service.GpsCloudSharingStatus
import com.example.service.RouteTrackingService
import com.example.service.WaypointRetentionPreset
import com.example.ui.MainViewModel
import com.example.ui.components.DailyRouteMapCard
import com.example.ui.components.RouteStatusNotesCard
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.RouteEtaResult
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapsScreen(
    viewModel: MainViewModel,
    hasAdminAccess: Boolean,
    onStartService: (Customer) -> Unit,
    onNavigateBackToRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onNavigateBackToRoute()
    }

    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val selectedDay by viewModel.selectedDay.collectAsState()
    val scopedCustomers by viewModel.visibleCustomers.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val trackingState by RouteTrackingService.trackingState.collectAsState()
    val activeStartPoint by viewModel.activeRouteStartPoint.collectAsState()
    val allRouteNotes by viewModel.allRouteNotes.collectAsState()
    val allRouteStops by viewModel.allRouteStops.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    var latestRouteEta by remember(selectedDay) { mutableStateOf<RouteEtaResult?>(null) }
    var gpsExpanded by remember { mutableStateOf(false) }
    var notesExpanded by remember { mutableStateOf(false) }

    val successAccent = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val successContainer = if (isDark) Color(0xFF0E2F1E) else Color(0xFFECFDF5)
    val successBorder = if (isDark) Color(0xFF22C55E).copy(alpha = 0.55f) else Color(0xFF16A34A)
    val warnAccent = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val warnContainer = if (isDark) Color(0xFF3A2A0A) else Color(0xFFFEF3C7)
    val dangerAccent = if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626)

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            RouteTrackingService.startTracking(context, currentTech.name, currentTech.id)
        }
    }

    val daysOfWeek = remember {
        listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    }
    val todayName = remember { MainViewModel.getTodayDayOfWeek().trim() }

    val dayCustomers = remember(scopedCustomers, selectedDay) {
        val sel = selectedDay.trim()
        scopedCustomers
            .filter {
                if (!it.isActive) return@filter false
                val day = it.serviceDayOfWeek.trim()
                day.equals(sel, ignoreCase = true) ||
                    day.startsWith(sel.take(3), ignoreCase = true) ||
                    sel.startsWith(day.take(3), ignoreCase = true)
            }
            .sortedWith(
                compareBy<Customer>(
                    { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                    { it.name.lowercase(Locale.US) },
                    { it.id }
                )
            )
    }

    val completedCustomerIds = remember(dayCustomers, selectedDay, allRouteStops, allReports) {
        dayCustomers.filter { cust ->
            WeeklyProgressCalculator.evaluateStopCompletion(
                customer = cust,
                dayOfWeek = cust.serviceDayOfWeek.ifBlank { selectedDay },
                allRouteStops = allRouteStops,
                allReports = allReports
            ).isCheckedOff
        }.map { it.id }.toSet()
    }

    val activeNotesForDayCount = remember(allRouteNotes, selectedDay) {
        val sel = selectedDay.trim()
        allRouteNotes.count { note ->
            !note.isResolved && (
                note.dayOfWeek.trim().equals(sel, ignoreCase = true) ||
                    note.dayOfWeek.trim().startsWith(sel.take(3), ignoreCase = true) ||
                    sel.startsWith(note.dayOfWeek.trim().take(3), ignoreCase = true)
                )
        }
    }

    val stopCountsByDay = remember(scopedCustomers, daysOfWeek) {
        daysOfWeek.associateWith { day ->
            scopedCustomers.count { cust ->
                if (!cust.isActive) return@count false
                val cDay = cust.serviceDayOfWeek.trim()
                cDay.equals(day, ignoreCase = true) ||
                    cDay.startsWith(day.take(3), ignoreCase = true) ||
                    day.startsWith(cDay.take(3), ignoreCase = true)
            }
        }
    }

    LaunchedEffect(scopedCustomers.size) {
        if (scopedCustomers.isNotEmpty()) {
            viewModel.autoAuditCustomerPinsIfNeeded()
        }
    }

    fun toggleGpsTracking() {
        if (trackingState.isTracking) {
            RouteTrackingService.stopTracking(context)
        } else {
            val fineGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarseGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (fineGranted || coarseGranted) {
                RouteTrackingService.startTracking(context, currentTech.name, currentTech.id)
            } else {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("maps_screen")
    ) {
        val isCompactHeight = maxHeight < 460.dp
        val isWideDock = maxWidth >= 480.dp

        val outerModifier = if (isCompactHeight) {
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        } else {
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        }

        Column(
            modifier = outerModifier
                .widthIn(max = 1000.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Refined Weekday Selector Strip (48dp touch targets, clean today indicator & counts)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("maps_day_selector_row")
            ) {
                items(daysOfWeek) { day ->
                    val isSelected = day.trim().equals(selectedDay.trim(), ignoreCase = true)
                    val isToday = day.trim().equals(todayName, ignoreCase = true)
                    val stopCount = stopCountsByDay[day] ?: 0
                    Surface(
                        onClick = { viewModel.setSelectedDay(day) },
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isSelected) 0.dp else 1.dp,
                            color = when {
                                isSelected -> Color.Transparent
                                isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            }
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .testTag("maps_day_chip_$day")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            if (isToday) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.primary
                                        )
                                )
                            }
                            Text(
                                text = day.take(3),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                            if (stopCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = "$stopCount",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Full-Viewport Dedicated Interactive Route Map Card
            val mapCardModifier = if (isCompactHeight) {
                Modifier
                    .fillMaxWidth()
                    .height(480.dp)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            }

            DailyRouteMapCard(
                selectedDay = selectedDay,
                stops = dayCustomers,
                allCustomers = scopedCustomers,
                completedCustomerIds = completedCustomerIds,
                onEtaResultChanged = { latestRouteEta = it },
                trackingState = trackingState,
                startLat = activeStartPoint.lat,
                startLon = activeStartPoint.lon,
                startLabel = activeStartPoint.label,
                startAddress = activeStartPoint.address,
                fillMaxHeight = true,
                onSelectCustomerProfile = { customer -> viewModel.openCustomerProfile(customer) },
                onStartService = onStartService,
                onOptimizeRoute = { viewModel.optimizeRouteNow() },
                onMoveStopUp = if (hasAdminAccess) {
                    { customer -> viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = true) }
                } else null,
                onMoveStopDown = if (hasAdminAccess) {
                    { customer -> viewModel.moveCustomerStopOrder(customer.id, selectedDay, moveUp = false) }
                } else null,
                modifier = mapCardModifier
            )

            // 3. Collapsible Route-Wide Technician Notes Drawer
            AnimatedVisibility(
                visible = notesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                RouteStatusNotesCard(
                    selectedDay = selectedDay,
                    notes = allRouteNotes,
                    isAdminView = false,
                    onPostNote = { tag, msg ->
                        viewModel.addRouteStatusNote(
                            dayOfWeek = selectedDay,
                            statusTag = tag,
                            message = msg
                        )
                    },
                    onToggleResolved = { noteId -> viewModel.toggleRouteNoteResolved(noteId) },
                    onDeleteNote = if (hasAdminAccess) {
                        { noteId -> viewModel.deleteRouteStatusNote(noteId) }
                    } else null,
                    defaultExpandedList = true
                )
            }

            // 4. Expandable Theme-Aware GPS Mileage & Route Tools Drawer
            AnimatedVisibility(
                visible = gpsExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (trackingState.isTracking) successContainer else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (trackingState.isTracking) successBorder else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Telemetry KPI Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GpsStatColumn(
                                value = "%.2f mi".format(Locale.US, trackingState.totalDistanceMiles),
                                label = "Miles Driven",
                                valueColor = if (trackingState.isTracking) successAccent else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier.height(32.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                            GpsStatColumn(
                                value = "${trackingState.durationMinutes} min",
                                label = "Shift Time",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier.height(32.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                            GpsStatColumn(
                                value = "${trackingState.waypoints.size}/${trackingState.maxRetainedWaypoints}",
                                label = "Points (${trackingState.retentionWindowMinutes / 60}h)",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Location-Sharing Status & Pause/Resume Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val shareBg = when (trackingState.cloudSharingStatus) {
                                GpsCloudSharingStatus.LIVE_SHARED -> successContainer
                                GpsCloudSharingStatus.RETRY_QUEUED -> warnContainer
                                GpsCloudSharingStatus.LOCAL_ONLY -> MaterialTheme.colorScheme.surfaceVariant
                                GpsCloudSharingStatus.OFF -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            }
                            val shareFg = when (trackingState.cloudSharingStatus) {
                                GpsCloudSharingStatus.LIVE_SHARED -> successAccent
                                GpsCloudSharingStatus.RETRY_QUEUED -> warnAccent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = shareBg,
                                border = BorderStroke(1.dp, shareFg.copy(alpha = 0.25f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${trackingState.cloudSharingStatus.label} • ID: ${trackingState.technicianId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = shareFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    RouteTrackingService.setLocationSharingEnabled(!trackingState.isLocationSharingEnabled)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = if (trackingState.isLocationSharingEnabled) "Pause" else "Resume",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Retention Presets
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Retention",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .padding(end = 4.dp)
                            )
                            WaypointRetentionPreset.entries.forEach { preset ->
                                val isSelected = trackingState.maxRetainedWaypoints == preset.maxWaypoints
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { RouteTrackingService.setRetentionPreset(preset) },
                                    label = {
                                        Text(
                                            text = "${preset.retentionWindowMinutes / 60}h / ${preset.maxWaypoints}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        // Route Tools Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { RouteTrackingService.resetMileage() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.optimizeRouteNow() },
                                enabled = dayCustomers.size >= 2,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AltRoute,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Optimize",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            FilledTonalButton(
                                onClick = onNavigateBackToRoute,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("maps_back_to_stops_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Stops",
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

            // 5. Sleek, Uncrowded Bottom Command Dock
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (trackingState.isTracking) successBorder else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                ),
                shadowElevation = if (isDark) 0.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gps_tracking_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Primary Next Stop Navigation CTA
                    if (dayCustomers.isNotEmpty()) {
                        val nextStop = dayCustomers.firstOrNull { it.id !in completedCustomerIds } ?: dayCustomers.first()
                        val nextStopIndex = dayCustomers.indexOfFirst { it.id == nextStop.id }.coerceAtLeast(0) + 1
                        val nextStopEta = latestRouteEta?.stopEtasByCustomerId?.get(nextStop.id)
                        Button(
                            onClick = {
                                val navDest = nextStop.address.trim().ifBlank { "${nextStop.latitude},${nextStop.longitude}" }
                                val encodedDest = Uri.encode(navDest)
                                val gmmIntentUri = Uri.parse("google.navigation:q=$encodedDest")
                                val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                                    setPackage("com.google.android.apps.maps")
                                }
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
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("maps_launch_next_nav_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val firstName = nextStop.name.split(" ").firstOrNull().orEmpty().ifBlank { nextStop.name }
                            val navLabel = if (nextStopEta != null) {
                                "Nav #$nextStopIndex • ${nextStopEta.formattedEta}"
                            } else {
                                "Nav #$nextStopIndex • $firstName"
                            }
                            Text(
                                text = navLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onNavigateBackToRoute,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("maps_back_to_stops_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Route,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Stop List",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // GPS Tracking Toggle Pill (unambiguous mi unit)
                    FilledTonalButton(
                        onClick = { toggleGpsTracking() },
                        colors = if (trackingState.isTracking) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = dangerAccent.copy(alpha = if (isDark) 0.24f else 0.12f),
                                contentColor = dangerAccent
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("maps_gps_toggle_btn")
                    ) {
                        if (trackingState.isTracking) {
                            Icon(
                                imageVector = Icons.Default.StopCircle,
                                contentDescription = "Stop GPS tracking",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            val milesLabel = "%.1f mi".format(Locale.US, trackingState.totalDistanceMiles)
                            Text(
                                text = if (isWideDock) "Stop • $milesLabel" else milesLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = "Start GPS tracking",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isWideDock) "Start GPS" else "GPS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Route Notes Drawer Toggle (with live badge count)
                    if (isWideDock) {
                        FilledTonalButton(
                            onClick = {
                                notesExpanded = !notesExpanded
                                if (notesExpanded) gpsExpanded = false
                            },
                            colors = if (notesExpanded || activeNotesForDayCount > 0) {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("maps_toggle_notes_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (activeNotesForDayCount > 0) "Notes ($activeNotesForDayCount)" else "Notes",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Surface(
                            onClick = {
                                notesExpanded = !notesExpanded
                                if (notesExpanded) gpsExpanded = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (notesExpanded || activeNotesForDayCount > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("maps_toggle_notes_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BadgedBox(
                                    badge = {
                                        if (activeNotesForDayCount > 0) {
                                            Badge {
                                                Text(
                                                    text = activeNotesForDayCount.coerceAtMost(99).toString(),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 9.sp,
                                                        fontFeatureSettings = "tnum"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Campaign,
                                        contentDescription = if (activeNotesForDayCount > 0) {
                                            "Route notes ($activeNotesForDayCount active)"
                                        } else {
                                            "Route notes"
                                        },
                                        tint = if (notesExpanded || activeNotesForDayCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Expand GPS Telemetry Drawer Button
                    IconButton(
                        onClick = {
                            gpsExpanded = !gpsExpanded
                            if (gpsExpanded) notesExpanded = false
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("maps_gps_expand_btn")
                    ) {
                        Icon(
                            imageVector = if (gpsExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (gpsExpanded) "Hide GPS details" else "Show GPS details",
                            tint = if (gpsExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsStatColumn(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 4.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
