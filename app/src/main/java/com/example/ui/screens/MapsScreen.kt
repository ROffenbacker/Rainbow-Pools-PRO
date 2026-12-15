package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.Customer
import com.example.data.model.WeeklyProgressCalculator
import com.example.service.RouteTrackingService
import com.example.ui.MainViewModel
import com.example.ui.components.DailyRouteMapCard
import com.example.ui.components.RouteStatusNotesCard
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
                compareBy<com.example.data.model.Customer>(
                    { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                    { it.name.lowercase() },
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("maps_screen")
    ) {
        val isCompactHeight = maxHeight < 460.dp

        val containerModifier = if (isCompactHeight) {
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp)
        } else {
            Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        }

        Column(
            modifier = containerModifier,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact Weekday filter row synced with Daily Route
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("maps_day_selector_row")
            ) {
                items(daysOfWeek) { day ->
                    val isSelected = day.trim().equals(selectedDay.trim(), ignoreCase = true)
                    val isToday = day.trim().equals(MainViewModel.getTodayDayOfWeek().trim(), ignoreCase = true)
                    val stopCount = remember(scopedCustomers, day) {
                        scopedCustomers.count {
                            val cDay = it.serviceDayOfWeek.trim()
                            (cDay.equals(day, ignoreCase = true) ||
                                cDay.startsWith(day.take(3), ignoreCase = true) ||
                                day.startsWith(cDay.take(3), ignoreCase = true)) && it.isActive
                        }
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setSelectedDay(day) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isToday) "${day.take(3)} • Today" else day.take(3),
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp
                                )
                                if (stopCount > 0) {
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("($stopCount)", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .height(30.dp)
                            .testTag("maps_day_chip_$day")
                    )
                }
            }

            // Full-Screen Dedicated Interactive Route Map Card (fills the entire page body)
            val mapCardModifier = if (isCompactHeight) {
                Modifier
                    .fillMaxWidth()
                    .height(520.dp)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            }

            androidx.compose.runtime.LaunchedEffect(scopedCustomers.size) {
                if (scopedCustomers.isNotEmpty()) {
                    viewModel.autoAuditCustomerPinsIfNeeded()
                }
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

            // Collapsible Route-Wide Technician Notes Drawer (keeps the Map Card huge by default)
            AnimatedVisibility(visible = notesExpanded) {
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

            // Expandable GPS Mileage & Route Tools Drawer (toggled from docked footer)
            AnimatedVisibility(visible = gpsExpanded) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (trackingState.isTracking) Color(0xFFF0FDF4) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (trackingState.isTracking) Color(0xFF16A34A) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "%.2f mi".format(Locale.US, trackingState.totalDistanceMiles),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (trackingState.isTracking) Color(0xFF15803D) else MaterialTheme.colorScheme.primary
                                )
                                Text("Miles Driven", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${trackingState.durationMinutes} min",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Shift Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${trackingState.waypoints.size}/${trackingState.maxRetainedWaypoints}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Retained Pts (${trackingState.retentionWindowMinutes / 60}h)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Location-Sharing Status Indicator & Toggle + Retention Presets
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
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when (trackingState.cloudSharingStatus) {
                                        com.example.service.GpsCloudSharingStatus.LIVE_SHARED -> Color(0xFFDCFCE7)
                                        com.example.service.GpsCloudSharingStatus.RETRY_QUEUED -> Color(0xFFFEF3C7)
                                        com.example.service.GpsCloudSharingStatus.LOCAL_ONLY -> Color(0xFFE2E8F0)
                                        com.example.service.GpsCloudSharingStatus.OFF -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = "${trackingState.cloudSharingStatus.label} • ID: ${trackingState.technicianId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = when (trackingState.cloudSharingStatus) {
                                            com.example.service.GpsCloudSharingStatus.LIVE_SHARED -> Color(0xFF15803D)
                                            com.example.service.GpsCloudSharingStatus.RETRY_QUEUED -> Color(0xFFB45309)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    RouteTrackingService.setLocationSharingEnabled(!trackingState.isLocationSharingEnabled)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = if (trackingState.isLocationSharingEnabled) "Pause Share" else "Resume Share",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Retention:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            com.example.service.WaypointRetentionPreset.entries.forEach { preset ->
                                val isSelected = trackingState.maxRetainedWaypoints == preset.maxWaypoints
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { RouteTrackingService.setRetentionPreset(preset) },
                                    label = {
                                        Text(
                                            text = "${preset.retentionWindowMinutes / 60}h/${preset.maxWaypoints}",
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { RouteTrackingService.resetMileage() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Reset Miles", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { viewModel.optimizeRouteNow() },
                                enabled = dayCustomers.size >= 2,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Optimize", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = onNavigateBackToRoute,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("maps_back_to_stops_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Stops", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // Single Compact Docked Bottom Deck (Nav #1 + Route Notes Drawer + GPS Toggle + Mileage Details)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (trackingState.isTracking) Color(0xFF16A34A) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gps_tracking_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("maps_launch_next_nav_btn")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            val firstName = nextStop.name.split(" ").firstOrNull() ?: nextStop.name
                            val navLabel = if (nextStopEta != null) {
                                "Nav #$nextStopIndex • ${nextStopEta.formattedEta}"
                            } else {
                                "Nav #$nextStopIndex: $firstName"
                            }
                            Text(
                                text = navLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onNavigateBackToRoute,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("maps_back_to_stops_btn")
                        ) {
                            Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop List", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    // Route Notes Drawer Toggle Button (with live active count badge)
                    FilledTonalButton(
                        onClick = {
                            notesExpanded = !notesExpanded
                            if (notesExpanded) gpsExpanded = false
                        },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = if (notesExpanded || activeNotesForDayCount > 0) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("maps_toggle_notes_btn")
                    ) {
                        Text(
                            text = if (activeNotesForDayCount > 0) "Notes ($activeNotesForDayCount)" else "Notes",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            if (trackingState.isTracking) {
                                RouteTrackingService.stopTracking(context)
                            } else {
                                val fineGranted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (fineGranted) {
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
                        },
                        colors = if (trackingState.isTracking) {
                            ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                        } else {
                            ButtonDefaults.buttonColors(containerColor = Color(0xFF0B2562))
                        },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (trackingState.isTracking) Color(0xFF86EFAC) else Color(0xFF38BDF8))
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (trackingState.isTracking) {
                                "Stop ${"%.1f".format(Locale.US, trackingState.totalDistanceMiles)}m"
                            } else {
                                "Start GPS"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    IconButton(
                        onClick = {
                            gpsExpanded = !gpsExpanded
                            if (gpsExpanded) notesExpanded = false
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (gpsExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (gpsExpanded) "Hide GPS details" else "Show GPS details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
