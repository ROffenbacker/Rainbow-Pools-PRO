package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.data.model.Customer
import com.example.service.RouteTrackingState
import com.example.ui.screens.getCustomerVisualTheme
import com.example.util.RouteOptimizer
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

private val DEPOT_LAT_LNG = LatLng(27.9897, -82.2789)

@Composable
fun DailyRouteMapCard(
    selectedDay: String,
    stops: List<Customer>,
    trackingState: RouteTrackingState,
    onSelectCustomerProfile: (Customer) -> Unit,
    onStartService: (Customer) -> Unit,
    modifier: Modifier = Modifier,
    allCustomers: List<Customer> = emptyList(),
    onOptimizeRoute: (() -> Unit)? = null,
    onMoveStopUp: ((Customer) -> Unit)? = null,
    onMoveStopDown: ((Customer) -> Unit)? = null,
    onReassignDay: ((Customer) -> Unit)? = null,
    schedulingTitle: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val hasLocationPermission = remember {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    // Default to Google Maps Satellite view
    var mapType by remember { mutableStateOf(MapType.SATELLITE) }
    val hasAnyActiveCustomer = allCustomers.any { it.isActive }
    var showAllActiveStops by remember(selectedDay, stops.size, hasAnyActiveCustomer) {
        mutableStateOf(stops.isEmpty() && hasAnyActiveCustomer)
    }

    val activeAllCustomers = remember(allCustomers) {
        allCustomers.filter { it.isActive }.sortedWith(compareBy({ it.serviceDayOfWeek }, { it.stopOrder }))
    }

    val displayedStops = remember(stops, activeAllCustomers, showAllActiveStops) {
        if (showAllActiveStops && activeAllCustomers.isNotEmpty()) {
            activeAllCustomers
        } else {
            stops
        }
    }

    var selectedStopIdState by remember(selectedDay) { mutableStateOf<String?>(null) }
    val selectedStop = remember(displayedStops, selectedStopIdState) {
        displayedStops.find { it.id == selectedStopIdState } ?: displayedStops.firstOrNull()
    }
    var isMapLoaded by remember { mutableStateOf(false) }
    var showTileLoadingPill by remember { mutableStateOf(false) }
    var preferBuiltInTileMap by remember { mutableStateOf(false) }
    var showFullscreenMap by remember { mutableStateOf(false) }
    var mapWidthPx by remember { mutableIntStateOf(0) }
    var mapHeightPx by remember { mutableIntStateOf(0) }
    var fallbackResetSignal by remember { mutableIntStateOf(0) }

    val validStopCoords = remember(displayedStops) {
        displayedStops.mapIndexed { index, cust ->
            val latLng = resolveSafeLatLng(cust, index)
            cust to latLng
        }
    }

    val routeOptimization = remember(displayedStops) {
        RouteOptimizer.optimizeRoute(
            DEPOT_LAT_LNG.latitude,
            DEPOT_LAT_LNG.longitude,
            displayedStops
        )
    }
    val currentDistanceMiles = remember(displayedStops) {
        RouteOptimizer.calculateTotalPathDistance(
            DEPOT_LAT_LNG.latitude,
            DEPOT_LAT_LNG.longitude,
            displayedStops
        )
    }
    val currentDriveMinutes = remember(currentDistanceMiles) {
        (currentDistanceMiles * 2.4).roundToInt()
    }
    val hasOptimizationOpportunity = remember(displayedStops, routeOptimization) {
        displayedStops.size >= 2 &&
            routeOptimization.savingsDistanceMiles > 0.05 &&
            routeOptimization.orderedCustomers.map { it.id } != displayedStops.map { it.id }
    }
    var showOptimizedPreview by remember(selectedDay, displayedStops, hasOptimizationOpportunity) {
        mutableStateOf(hasOptimizationOpportunity)
    }
    val optimizedStopCoords = remember(routeOptimization, validStopCoords) {
        val coordMap = validStopCoords.associate { (cust, latLng) -> cust.id to latLng }
        routeOptimization.orderedCustomers.mapIndexed { idx, cust ->
            cust to (coordMap[cust.id] ?: resolveSafeLatLng(cust, idx))
        }
    }

    val isPlaceholderApiKey = remember {
        val key = BuildConfig.MAPS_API_KEY.trim()
        key.isBlank() || key == "MY_MAPS_API_KEY" || key.startsWith("YOUR_")
    }

    val isPlayServicesAvailable = remember(context) {
        try {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    val canAttemptGoogleSdk = !isPlaceholderApiKey && isPlayServicesAvailable

    // Watchdog: if live Google Maps tiles fail to load within 4.5s (e.g., restricted key or emulator GL issue),
    // automatically switch to our tile-backed Satellite Map so users never stare at a blank screen.
    LaunchedEffect(canAttemptGoogleSdk, preferBuiltInTileMap) {
        if (canAttemptGoogleSdk && !preferBuiltInTileMap) {
            try {
                MapsInitializer.initialize(context.applicationContext, MapsInitializer.Renderer.LATEST) { _ -> }
            } catch (_: Exception) {
            }
            if (!isMapLoaded) {
                showTileLoadingPill = true
                delay(4500L)
                showTileLoadingPill = false
                if (!isMapLoaded) {
                    preferBuiltInTileMap = true
                }
            }
        } else {
            showTileLoadingPill = false
        }
    }

    val initialCenter = validStopCoords.firstOrNull()?.second ?: DEPOT_LAT_LNG
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialCenter, 12.5f)
    }

    fun fitCameraToStops(state: CameraPositionState, widthPx: Int, heightPx: Int, animateCamera: Boolean = true) {
        scope.launch {
            try {
                val update = if (validStopCoords.isEmpty()) {
                    CameraUpdateFactory.newLatLngZoom(DEPOT_LAT_LNG, 12.5f)
                } else if (validStopCoords.size == 1) {
                    CameraUpdateFactory.newLatLngZoom(validStopCoords.first().second, 15.5f)
                } else {
                    val builder = LatLngBounds.Builder()
                    validStopCoords.forEach { (_, latLng) -> builder.include(latLng) }
                    val first = validStopCoords.first().second
                    if (abs(first.latitude - DEPOT_LAT_LNG.latitude) < 0.6 &&
                        abs(first.longitude - DEPOT_LAT_LNG.longitude) < 0.6
                    ) {
                        builder.include(DEPOT_LAT_LNG)
                    }
                    if (widthPx > 0 && heightPx > 0) {
                        CameraUpdateFactory.newLatLngBounds(builder.build(), widthPx, heightPx, 64)
                    } else {
                        CameraUpdateFactory.newLatLngZoom(first, 12.5f)
                    }
                }
                if (animateCamera && isMapLoaded) {
                    state.animate(update)
                } else {
                    state.move(update)
                }
            } catch (_: Exception) {
                try {
                    val target = validStopCoords.firstOrNull()?.second ?: DEPOT_LAT_LNG
                    state.move(CameraUpdateFactory.newLatLngZoom(target, 12.5f))
                } catch (_: Exception) {
                }
            }
        }
    }

    LaunchedEffect(selectedDay, validStopCoords, isMapLoaded, mapWidthPx, mapHeightPx, preferBuiltInTileMap) {
        if (canAttemptGoogleSdk && !preferBuiltInTileMap && mapWidthPx > 0 && mapHeightPx > 0) {
            fitCameraToStops(cameraPositionState, mapWidthPx, mapHeightPx, animateCamera = isMapLoaded)
        }
    }

    val useFallbackVectorMap = !canAttemptGoogleSdk || preferBuiltInTileMap
    val isSatelliteView = mapType == MapType.SATELLITE || mapType == MapType.HYBRID
    val mapModeSubtitle = when (mapType) {
        MapType.SATELLITE -> "Satellite"
        MapType.HYBRID -> "Hybrid"
        else -> "Street"
    }
    val mapToggleChipText = when (mapType) {
        MapType.SATELLITE -> "Sat"
        MapType.HYBRID -> "Hybrid"
        else -> "Map"
    }
    val nextMapType: () -> Unit = {
        mapType = when (mapType) {
            MapType.SATELLITE -> MapType.HYBRID
            MapType.HYBRID -> MapType.NORMAL
            else -> MapType.SATELLITE
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_route_map_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Map Header Controls Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF0F7FC))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = "Route Map",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                showAllActiveStops -> "All Active Routes Map"
                                !schedulingTitle.isNullOrBlank() -> schedulingTitle
                                else -> "$selectedDay Route Map"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0B2562),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = when {
                            stops.isEmpty() && showAllActiveStops && displayedStops.isNotEmpty() ->
                                "No $selectedDay stops • Showing all ${displayedStops.size} active pools"
                            displayedStops.isEmpty() -> "No stops scheduled"
                            else -> "${displayedStops.size} stop markers • $mapModeSubtitle"
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Color(0xFF0288D1),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compact Map Tool Buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Scope toggle when allCustomers is available and differs from day stops
                    if (activeAllCustomers.isNotEmpty() && activeAllCustomers.size != stops.size) {
                        Surface(
                            onClick = { showAllActiveStops = !showAllActiveStops },
                            shape = RoundedCornerShape(8.dp),
                            color = if (showAllActiveStops) Color(0xFF0284C7) else Color.White,
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("map_scope_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = if (showAllActiveStops) "All (${activeAllCustomers.size})" else "Day (${stops.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (showAllActiveStops) Color.White else Color(0xFF0B2562)
                                )
                            }
                        }
                    }

                    // Satellite / Hybrid / Street Toggle (Defaults to Satellite)
                    Surface(
                        onClick = nextMapType,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSatelliteView) Color(0xFF0B2562) else Color.White,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("map_type_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = "Toggle Satellite",
                                tint = if (isSatelliteView) Color.White else Color(0xFF0B2562),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = mapToggleChipText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (isSatelliteView) Color.White else Color(0xFF0B2562)
                            )
                        }
                    }

                    // Allow instant switching between Google Maps SDK and Satellite Tiles if Google Maps is blank
                    if (canAttemptGoogleSdk) {
                        Surface(
                            onClick = {
                                preferBuiltInTileMap = !preferBuiltInTileMap
                                if (!preferBuiltInTileMap) {
                                    isMapLoaded = false
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("map_render_mode_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 7.dp)
                            ) {
                                Text(
                                    text = if (preferBuiltInTileMap) "SDK" else "Tiles",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0B2562)
                                )
                            }
                        }
                    }

                    // Re-center / Fit All Stops
                    Surface(
                        onClick = {
                            if (useFallbackVectorMap) {
                                fallbackResetSignal += 1
                            } else {
                                fitCameraToStops(cameraPositionState, mapWidthPx, mapHeightPx)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ZoomOutMap,
                                contentDescription = "Fit All Stops",
                                tint = Color(0xFF0B2562),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Fullscreen Expand Map Button
                    Surface(
                        onClick = { showFullscreenMap = true },
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("expand_route_map_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Expand Map",
                                tint = Color(0xFF0B2562),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // Embedded Route Map (Live GoogleMap SDK, or Tile-Backed Geo-Projected Map)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .onSizeChanged {
                        mapWidthPx = it.width
                        mapHeightPx = it.height
                    }
                    .testTag("google_route_map_container")
            ) {
                if (useFallbackVectorMap) {
                    InteractiveRouteFallbackCanvas(
                        validStopCoords = validStopCoords,
                        optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity) optimizedStopCoords else emptyList(),
                        selectedStopId = selectedStop?.id,
                        trackingState = trackingState,
                        mapType = mapType,
                        resetSignal = fallbackResetSignal,
                        allowDragPan = false,
                        onStopSelected = { customer -> selectedStopIdState = customer.id },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("fallback_route_map_canvas")
                    )
                } else {
                    RouteGoogleMapContent(
                        cameraPositionState = cameraPositionState,
                        mapType = mapType,
                        hasLocationPermission = hasLocationPermission,
                        validStopCoords = validStopCoords,
                        optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity) optimizedStopCoords else emptyList(),
                        selectedStopId = selectedStop?.id,
                        trackingState = trackingState,
                        onMapLoaded = {
                            isMapLoaded = true
                            showTileLoadingPill = false
                        },
                        onStopSelected = { customer ->
                            selectedStopIdState = customer.id
                            val match = validStopCoords.find { it.first.id == customer.id }?.second
                            if (match != null) {
                                scope.launch {
                                    cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(match, 16f))
                                }
                            }
                        }
                    )

                    if (!isMapLoaded && showTileLoadingPill) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xCC0B2562),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Loading $mapModeSubtitle view...",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Route Distance, Optimized Path Comparison & Scheduling Action Strip
            if (displayedStops.isNotEmpty()) {
                Surface(
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_route_summary_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Route,
                                contentDescription = null,
                                tint = Color(0xFF0284C7),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${"%.1f".format(java.util.Locale.US, currentDistanceMiles)} mi • $currentDriveMinutes min drive",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0B2562),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (hasOptimizationOpportunity) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = { showOptimizedPreview = !showOptimizedPreview },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (showOptimizedPreview) Color(0xFFFEF3C7) else Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .testTag("map_preview_optimized_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF59E0B))
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (showOptimizedPreview) "Opt Path On" else "Opt Path",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                }

                                if (onOptimizeRoute != null && !showAllActiveStops) {
                                    Surface(
                                        onClick = onOptimizeRoute,
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF0B2562),
                                        modifier = Modifier
                                            .height(28.dp)
                                            .testTag("map_optimize_route_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 9.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AltRoute,
                                                contentDescription = "Optimize Route",
                                                tint = Color(0xFFF5BD02),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Optimize (-${routeOptimization.savingsDistanceMiles} mi)",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFDCFCE7),
                                border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("map_optimal_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF15803D),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Optimal Path",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF15803D)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Stop Quick-Jump Strip (1-tap camera pan to any marker)
            if (displayedStops.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(displayedStops) { index, cust ->
                        val isSelected = selectedStop?.id == cust.id
                        val theme = getCustomerVisualTheme(cust)
                        Surface(
                            onClick = {
                                selectedStopIdState = cust.id
                                val target = validStopCoords.getOrNull(index)?.second
                                if (target != null && !useFallbackVectorMap) {
                                    scope.launch {
                                        cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 15f))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) theme.primaryColor else Color.White,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) theme.primaryColor else Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Black,
                                    color = if (isSelected) Color.White else theme.primaryColor
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = cust.name.split(" ").firstOrNull() ?: cust.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF1E293B),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Selected Stop Info & Route Scheduling Drawer inside Map Card
            AnimatedVisibility(visible = selectedStop != null) {
                selectedStop?.let { stop ->
                    val stopZeroIdx = displayedStops.indexOfFirst { it.id == stop.id }.coerceAtLeast(0)
                    val stopIdx = stopZeroIdx + 1
                    val optimizedRank = routeOptimization.orderedCustomers.indexOfFirst { it.id == stop.id }.takeIf { it >= 0 }?.plus(1)
                    val prevCoord = if (stopZeroIdx == 0) DEPOT_LAT_LNG else validStopCoords.getOrNull(stopZeroIdx - 1)?.second ?: DEPOT_LAT_LNG
                    val currCoord = validStopCoords.getOrNull(stopZeroIdx)?.second ?: resolveSafeLatLng(stop, stopZeroIdx)
                    val legMiles = RouteOptimizer.calculateDistanceMiles(
                        prevCoord.latitude,
                        prevCoord.longitude,
                        currCoord.latitude,
                        currCoord.longitude
                    )
                    val legMinutes = (legMiles * 2.4).roundToInt().coerceAtLeast(1)
                    val theme = getCustomerVisualTheme(stop)
                    val showSchedulingControls = !showAllActiveStops &&
                        (onMoveStopUp != null || onMoveStopDown != null || onReassignDay != null)

                    Surface(
                        color = Color.White,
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectCustomerProfile(stop) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(theme.primaryColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$stopIdx",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stop.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${stop.address} • ${stop.poolType}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val legPrefix = if (stopZeroIdx == 0) "From Depot" else "From #$stopZeroIdx"
                                        val optSuffix = if (hasOptimizationOpportunity && optimizedRank != null && optimizedRank != stopIdx) {
                                            " • Opt #$optimizedRank"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "$legPrefix: ${"%.1f".format(java.util.Locale.US, legMiles)} mi (~$legMinutes min)$optSuffix",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color(0xFF0284C7),
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            val coord = resolveSafeLatLng(stop, stopIdx - 1)
                                            val gmmIntentUri = Uri.parse("google.navigation:q=${coord.latitude},${coord.longitude}")
                                            val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                                                setPackage("com.google.android.apps.maps")
                                            }
                                            try {
                                                context.startActivity(mapIntent)
                                            } catch (_: Exception) {
                                                val fallbackUri = Uri.parse("geo:${coord.latitude},${coord.longitude}?q=${Uri.encode(stop.address)}")
                                                context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Go", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = { onStartService(stop) },
                                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Service", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (showSchedulingControls) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (onMoveStopUp != null) {
                                        Surface(
                                            onClick = { onMoveStopUp(stop) },
                                            enabled = stopZeroIdx > 0,
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (stopZeroIdx > 0) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
                                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                                .testTag("map_move_stop_up")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ArrowUpward,
                                                    contentDescription = "Move stop earlier",
                                                    tint = if (stopZeroIdx > 0) Color(0xFF0B2562) else Color(0xFF94A3B8),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Earlier",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (stopZeroIdx > 0) Color(0xFF0B2562) else Color(0xFF94A3B8)
                                                )
                                            }
                                        }
                                    }
                                    if (onMoveStopDown != null) {
                                        val canMoveDown = stopZeroIdx < displayedStops.size - 1
                                        Surface(
                                            onClick = { onMoveStopDown(stop) },
                                            enabled = canMoveDown,
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (canMoveDown) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
                                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                                .testTag("map_move_stop_down")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ArrowDownward,
                                                    contentDescription = "Move stop later",
                                                    tint = if (canMoveDown) Color(0xFF0B2562) else Color(0xFF94A3B8),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Later",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (canMoveDown) Color(0xFF0B2562) else Color(0xFF94A3B8)
                                                )
                                            }
                                        }
                                    }
                                    if (onReassignDay != null) {
                                        Surface(
                                            onClick = { onReassignDay(stop) },
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFE0F2FE),
                                            border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(32.dp)
                                                .testTag("map_reassign_day")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CalendarToday,
                                                    contentDescription = "Reschedule Day",
                                                    tint = Color(0xFF0369A1),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Reschedule",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0369A1)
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
    }

    // Full-Screen Interactive Route Map Modal
    if (showFullscreenMap) {
        Dialog(
            onDismissRequest = { showFullscreenMap = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                val fullCameraState = rememberCameraPositionState {
                    position = cameraPositionState.position
                }
                var fullMapWidthPx by remember { mutableIntStateOf(0) }
                var fullMapHeightPx by remember { mutableIntStateOf(0) }
                var fullResetSignal by remember { mutableIntStateOf(0) }

                LaunchedEffect(fullMapWidthPx, fullMapHeightPx) {
                    if (!useFallbackVectorMap && fullMapWidthPx > 0 && fullMapHeightPx > 0) {
                        fitCameraToStops(fullCameraState, fullMapWidthPx, fullMapHeightPx)
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Fullscreen Top Bar
                    Surface(
                        color = Color(0xFF0B2562),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = Color(0xFF38BDF8))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (showAllActiveStops) "All Active Dispatch Map" else "$selectedDay Dispatch Map",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${displayedStops.size} Pool Stops • Tap any pin for details",
                                        color = Color(0xFFBAE6FD),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (hasOptimizationOpportunity && onOptimizeRoute != null && !showAllActiveStops) {
                                    Surface(
                                        onClick = onOptimizeRoute,
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF5BD02)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.AltRoute, contentDescription = null, tint = Color(0xFF0B2562), modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Optimize (-${routeOptimization.savingsDistanceMiles} mi)",
                                                color = Color(0xFF0B2562),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = nextMapType,
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = mapModeSubtitle,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        if (useFallbackVectorMap) {
                                            fullResetSignal += 1
                                        } else {
                                            fitCameraToStops(fullCameraState, fullMapWidthPx, fullMapHeightPx)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = "Fit Bounds", tint = Color.White)
                                }

                                IconButton(
                                    onClick = { showFullscreenMap = false },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close Fullscreen", tint = Color.White)
                                }
                            }
                        }
                    }

                    // Fullscreen Map Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged {
                                fullMapWidthPx = it.width
                                fullMapHeightPx = it.height
                            }
                    ) {
                        if (useFallbackVectorMap) {
                            InteractiveRouteFallbackCanvas(
                                validStopCoords = validStopCoords,
                                optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity) optimizedStopCoords else emptyList(),
                                selectedStopId = selectedStop?.id,
                                trackingState = trackingState,
                                mapType = mapType,
                                resetSignal = fullResetSignal,
                                allowDragPan = true,
                                onStopSelected = { customer -> selectedStopIdState = customer.id },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            RouteGoogleMapContent(
                                cameraPositionState = fullCameraState,
                                mapType = mapType,
                                hasLocationPermission = hasLocationPermission,
                                validStopCoords = validStopCoords,
                                optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity) optimizedStopCoords else emptyList(),
                                selectedStopId = selectedStop?.id,
                                trackingState = trackingState,
                                onMapLoaded = { fitCameraToStops(fullCameraState, fullMapWidthPx, fullMapHeightPx) },
                                onStopSelected = { customer ->
                                    selectedStopIdState = customer.id
                                }
                            )
                        }
                    }

                    // Selected Stop Bottom Sheet Bar
                    selectedStop?.let { stop ->
                        val stopIdx = displayedStops.indexOfFirst { it.id == stop.id }.takeIf { it >= 0 }?.plus(1) ?: 1
                        val theme = getCustomerVisualTheme(stop)
                        Surface(
                            shadowElevation = 8.dp,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Stop #$stopIdx · ${stop.name}",
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stop.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (stop.gateCode.isNotBlank()) {
                                        Text(
                                            text = "Gate: ${stop.gateCode} • ${stop.poolType} (${stop.poolGallons / 1000}k gal)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = theme.primaryColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        showFullscreenMap = false
                                        onStartService(stop)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Service Pool", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun lonToWorldX(lon: Double): Double = (lon + 180.0) / 360.0

private fun latToWorldY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.05112878, 85.05112878)
    val rad = Math.toRadians(clamped)
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
}

/**
 * Interactive Web-Mercator raster tile & geo-projected route map rendered when Google Maps SDK
 * tiles are unavailable (e.g. unconfigured MAPS_API_KEY or emulator Play Services tile block).
 * Streams Esri World Imagery (Satellite), Hybrid road/place overlays, or Street map tiles
 * directly aligned under Depot marker, dashed route sequence polyline, live GPS breadcrumb trail,
 * and clickable numbered pool stop pins, with styled offline backing when offline/in unit tests.
 */
@Composable
private fun InteractiveRouteFallbackCanvas(
    validStopCoords: List<Pair<Customer, LatLng>>,
    optimizedStopCoords: List<Pair<Customer, LatLng>>,
    selectedStopId: String?,
    trackingState: RouteTrackingState,
    mapType: MapType,
    resetSignal: Int,
    allowDragPan: Boolean,
    onStopSelected: (Customer) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isSatelliteView = mapType == MapType.SATELLITE || mapType == MapType.HYBRID
    val isHybridView = mapType == MapType.HYBRID

    val showDepot = validStopCoords.isEmpty() || (
        abs(validStopCoords.first().second.latitude - DEPOT_LAT_LNG.latitude) < 0.6 &&
            abs(validStopCoords.first().second.longitude - DEPOT_LAT_LNG.longitude) < 0.6
        )

    val allGeoPoints = remember(validStopCoords, trackingState.waypoints, showDepot) {
        buildList {
            if (showDepot) add(DEPOT_LAT_LNG)
            validStopCoords.forEach { (_, latLng) -> add(latLng) }
            if (trackingState.isTracking) {
                add(LatLng(trackingState.currentLat, trackingState.currentLng))
            }
            trackingState.waypoints.forEach { add(LatLng(it.latitude, it.longitude)) }
            if (isEmpty()) add(DEPOT_LAT_LNG)
        }
    }

    val minWorldX = remember(allGeoPoints) { allGeoPoints.minOf { lonToWorldX(it.longitude) } }
    val maxWorldX = remember(allGeoPoints) { allGeoPoints.maxOf { lonToWorldX(it.longitude) } }
    val minWorldY = remember(allGeoPoints) { allGeoPoints.minOf { latToWorldY(it.latitude) } }
    val maxWorldY = remember(allGeoPoints) { allGeoPoints.maxOf { latToWorldY(it.latitude) } }
    val baseCenterWorldX = (minWorldX + maxWorldX) / 2.0
    val baseCenterWorldY = (minWorldY + maxWorldY) / 2.0

    var zoomDelta by remember(validStopCoords, resetSignal) { mutableIntStateOf(0) }
    var panWorldDx by remember(validStopCoords, resetSignal) { mutableFloatStateOf(0f) }
    var panWorldDy by remember(validStopCoords, resetSignal) { mutableFloatStateOf(0f) }

    val bgGradient = if (isSatelliteView) {
        Brush.linearGradient(
            colors = listOf(Color(0xFF0F2922), Color(0xFF153830), Color(0xFF102A3A))
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0xFFEFF6FB), Color(0xFFE3EEF8), Color(0xFFDCE9F5))
        )
    }
    val gridColor = if (isSatelliteView) Color(0x28A7F3D0) else Color(0x3364748B)
    val roadColor = if (isSatelliteView) Color(0x45E2E8F0) else Color(0xAAFFFFFF)
    val routeLineColor = if (isSatelliteView) Color(0xFF38BDF8) else Color(0xFF0284C7)

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .background(bgGradient)
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val tileDp = 256.dp
        val tilePx = with(density) { tileDp.toPx() }.coerceAtLeast(1f)

        val autoZoom = remember(minWorldX, maxWorldX, minWorldY, maxWorldY, widthPx, heightPx, allGeoPoints.size) {
            if (allGeoPoints.size <= 1) {
                14
            } else {
                val dx = (maxWorldX - minWorldX).coerceAtLeast(1e-5)
                val dy = (maxWorldY - minWorldY).coerceAtLeast(1e-5)
                var chosen = 10
                for (z in 16 downTo 9) {
                    val worldPx = tilePx * (1 shl z)
                    if (dx * worldPx <= widthPx * 0.72f && dy * worldPx <= heightPx * 0.72f) {
                        chosen = z
                        break
                    }
                }
                chosen
            }
        }
        val zoom = (autoZoom + zoomDelta).coerceIn(8, 17)
        val numTiles = 1 shl zoom
        val worldPx = tilePx * numTiles
        val centerWorldX = (baseCenterWorldX + panWorldDx).coerceIn(0.0, 1.0)
        val centerWorldY = (baseCenterWorldY + panWorldDy).coerceIn(0.01, 0.99)
        val topLeftWorldPxX = (centerWorldX * worldPx) - (widthPx / 2.0)
        val topLeftWorldPxY = (centerWorldY * worldPx) - (heightPx / 2.0)

        fun project(latLng: LatLng): Offset {
            val wx = lonToWorldX(latLng.longitude)
            val wy = latToWorldY(latLng.latitude)
            return Offset(
                x = ((wx * worldPx) - topLeftWorldPxX).toFloat(),
                y = ((wy * worldPx) - topLeftWorldPxY).toFloat()
            )
        }

        val minTileX = floor(topLeftWorldPxX / tilePx).toInt()
        val maxTileX = floor((topLeftWorldPxX + widthPx) / tilePx).toInt()
        val minTileY = floor(topLeftWorldPxY / tilePx).toInt().coerceIn(0, numTiles - 1)
        val maxTileY = floor((topLeftWorldPxY + heightPx) / tilePx).toInt().coerceIn(0, numTiles - 1)

        val visibleTiles = remember(zoom, minTileX, maxTileX, minTileY, maxTileY) {
            buildList {
                for (ty in minTileY..maxTileY) {
                    for (tx in minTileX..maxTileX) {
                        val wrappedX = ((tx % numTiles) + numTiles) % numTiles
                        add(Triple(tx, ty, wrappedX))
                    }
                }
            }.take(20)
        }

        // 1. Offline styled geo-plot canvas beneath live raster tiles
        val projectedStops = remember(validStopCoords, zoom, centerWorldX, centerWorldY, widthPx, heightPx) {
            validStopCoords.mapIndexed { index, (customer, latLng) ->
                Triple(index, customer, project(latLng))
            }
        }
        val projectedOptimizedStops = remember(optimizedStopCoords, zoom, centerWorldX, centerWorldY, widthPx, heightPx) {
            optimizedStopCoords.map { (_, latLng) -> project(latLng) }
        }
        val projectedDepot = if (showDepot) project(DEPOT_LAT_LNG) else null

        val interactionModifier = if (allowDragPan) {
            Modifier
                .fillMaxSize()
                .pointerInput(worldPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        panWorldDx -= (dragAmount.x / worldPx).toFloat()
                        panWorldDy -= (dragAmount.y / worldPx).toFloat()
                    }
                }
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = interactionModifier) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (isSatelliteView) {
                    drawRect(
                        color = Color(0x1810B981),
                        topLeft = Offset(size.width * 0.08f, size.height * 0.12f),
                        size = Size(size.width * 0.28f, size.height * 0.26f)
                    )
                    drawRect(
                        color = Color(0x1406B6D4),
                        topLeft = Offset(size.width * 0.62f, size.height * 0.54f),
                        size = Size(size.width * 0.26f, size.height * 0.24f)
                    )
                }

                for (i in 1..4) {
                    val x = size.width * (i / 5f)
                    val y = size.height * (i / 5f)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                drawLine(
                    color = roadColor,
                    start = Offset(0f, size.height * 0.36f),
                    end = Offset(size.width, size.height * 0.44f),
                    strokeWidth = 3.dp.toPx()
                )
                drawLine(
                    color = roadColor,
                    start = Offset(size.width * 0.48f, 0f),
                    end = Offset(size.width * 0.54f, size.height),
                    strokeWidth = 3.dp.toPx()
                )
            }

            // 2. Live Web-Mercator Satellite / Hybrid / Street raster tiles (Esri World Imagery & Street)
            visibleTiles.forEach { (tx, ty, wrappedX) ->
                val offsetX = ((tx * tilePx) - topLeftWorldPxX).roundToInt()
                val offsetY = ((ty * tilePx) - topLeftWorldPxY).roundToInt()
                val baseTileUrl = if (isSatelliteView) {
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$ty/$wrappedX"
                } else {
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$zoom/$ty/$wrappedX"
                }

                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(baseTileUrl)
                        .addHeader("User-Agent", "RainbowPoolsAndroid/14.0")
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .offset { IntOffset(offsetX, offsetY) }
                        .size(tileDp + 1.dp)
                )

                if (isHybridView) {
                    val labelsUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$zoom/$ty/$wrappedX"
                    val roadsUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$zoom/$ty/$wrappedX"
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(roadsUrl)
                            .addHeader("User-Agent", "RainbowPoolsAndroid/14.0")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .size(tileDp + 1.dp)
                    )
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(labelsUrl)
                            .addHeader("User-Agent", "RainbowPoolsAndroid/14.0")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .size(tileDp + 1.dp)
                    )
                }
            }

            // 3. Vector Route Polylines + Pin Tap Handling over the satellite/street tiles
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(projectedStops) {
                        detectTapGestures { tap ->
                            val hit = projectedStops.minByOrNull { (_, _, pos) ->
                                hypot((tap.x - pos.x).toDouble(), (tap.y - pos.y).toDouble())
                            }
                            if (hit != null) {
                                val dist = hypot((tap.x - hit.third.x).toDouble(), (tap.y - hit.third.y).toDouble())
                                if (dist <= 44.dp.toPx()) {
                                    onStopSelected(hit.second)
                                }
                            }
                        }
                    }
            ) {
                val polyOffsets = buildList {
                    if (projectedDepot != null && projectedStops.isNotEmpty()) add(projectedDepot)
                    projectedStops.forEach { add(it.third) }
                }
                if (polyOffsets.size >= 2) {
                    val routePath = Path().apply {
                        moveTo(polyOffsets.first().x, polyOffsets.first().y)
                        polyOffsets.drop(1).forEach { pt -> lineTo(pt.x, pt.y) }
                    }
                    // High-contrast casing so route line pops over satellite foliage & roofs
                    drawPath(
                        path = routePath,
                        color = Color(0xCC0B1F4D),
                        style = Stroke(width = 6.dp.toPx())
                    )
                    drawPath(
                        path = routePath,
                        color = routeLineColor,
                        style = Stroke(
                            width = 3.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f)
                        )
                    )
                }

                // Optimized TSP Path Overlay (Amber Gold dashed comparison path)
                if (projectedOptimizedStops.size >= 2) {
                    val optOffsets = buildList {
                        if (projectedDepot != null) add(projectedDepot)
                        addAll(projectedOptimizedStops)
                    }
                    val optPath = Path().apply {
                        moveTo(optOffsets.first().x, optOffsets.first().y)
                        optOffsets.drop(1).forEach { pt -> lineTo(pt.x, pt.y) }
                    }
                    drawPath(
                        path = optPath,
                        color = Color(0xFFF59E0B),
                        style = Stroke(
                            width = 3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f)
                        )
                    )
                }

                // Live GPS Breadcrumb Trail
                if (trackingState.waypoints.size >= 2) {
                    val trailPath = Path().apply {
                        val first = project(LatLng(trackingState.waypoints.first().latitude, trackingState.waypoints.first().longitude))
                        moveTo(first.x, first.y)
                        trackingState.waypoints.drop(1).forEach { wp ->
                            val p = project(LatLng(wp.latitude, wp.longitude))
                            lineTo(p.x, p.y)
                        }
                    }
                    drawPath(
                        path = trailPath,
                        color = Color(0xFF22C55E),
                        style = Stroke(width = 3.5.dp.toPx())
                    )
                }
            }
        }

        // Depot Pin
        if (projectedDepot != null) {
            val depotPx = with(density) { 15.dp.toPx() }
            Surface(
                shape = CircleShape,
                color = Color(0xFF0B2562),
                border = BorderStroke(2.dp, Color.White),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (projectedDepot.x - depotPx).roundToInt(),
                            (projectedDepot.y - depotPx).roundToInt()
                        )
                    }
                    .size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.HomeWork,
                        contentDescription = "Rainbow Pools HQ Depot",
                        tint = Color(0xFFF5BD02),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Live Technician Truck Pin
        if (trackingState.isTracking) {
            val truckOffset = project(LatLng(trackingState.currentLat, trackingState.currentLng))
            val halfPx = with(density) { 16.dp.toPx() }
            Surface(
                shape = CircleShape,
                color = Color(0xFF16A34A),
                border = BorderStroke(2.dp, Color.White),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (truckOffset.x - halfPx).roundToInt(),
                            (truckOffset.y - halfPx).roundToInt()
                        )
                    }
                    .size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = "Technician Truck",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Numbered Customer Stop Markers
        projectedStops.forEach { (index, customer, pos) ->
            val isSelected = customer.id == selectedStopId
            val theme = getCustomerVisualTheme(customer)
            val pinSize = if (isSelected) 36.dp else 30.dp
            val halfPinPx = with(density) { (pinSize / 2).toPx() }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (pos.x - halfPinPx).roundToInt(),
                            (pos.y - halfPinPx).roundToInt()
                        )
                    }
                    .clickable { onStopSelected(customer) }
                    .testTag("fallback_map_pin_${customer.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(pinSize)
                        .shadow(if (isSelected) 6.dp else 3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(if (isSelected) Color(0xFF0B2562) else theme.primaryColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 2.dp,
                            color = if (isSelected) Color(0xFFF5BD02) else Color.White,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${index + 1}",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = if (isSelected) 14.sp else 12.sp
                    )
                }
            }
        }

        // Top-left Mode Badge
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isSatelliteView) Color(0xCC0B1F4D) else Color(0xE6FFFFFF),
            border = BorderStroke(1.dp, if (isSatelliteView) Color(0x557DD3FC) else Color(0xFFCBD5E1)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = if (isSatelliteView) "SATELLITE ROUTE PLOT" else "STREET ROUTE PLOT",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.ExtraBold,
                color = if (isSatelliteView) Color(0xFF7DD3FC) else Color(0xFF0B2562),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // Compact + / - Zoom Controls (top-right)
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Surface(
                onClick = { zoomDelta = (zoomDelta + 1).coerceAtMost(4) },
                shape = RoundedCornerShape(8.dp),
                color = Color(0xE6FFFFFF),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier.size(30.dp).testTag("map_zoom_in_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = Color(0xFF0B2562), modifier = Modifier.size(16.dp))
                }
            }
            Surface(
                onClick = { zoomDelta = (zoomDelta - 1).coerceAtLeast(-4) },
                shape = RoundedCornerShape(8.dp),
                color = Color(0xE6FFFFFF),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier.size(30.dp).testTag("map_zoom_out_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = Color(0xFF0B2562), modifier = Modifier.size(16.dp))
                }
            }
        }

        // Tile Attribution Badge (bottom-right)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0x99000000),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
        ) {
            Text(
                text = "© Esri",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 9.sp,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun RouteGoogleMapContent(
    cameraPositionState: CameraPositionState,
    mapType: MapType,
    hasLocationPermission: Boolean,
    validStopCoords: List<Pair<Customer, LatLng>>,
    optimizedStopCoords: List<Pair<Customer, LatLng>>,
    selectedStopId: String?,
    trackingState: RouteTrackingState,
    onMapLoaded: () -> Unit,
    onStopSelected: (Customer) -> Unit
) {
    val routePolylinePoints = remember(validStopCoords) {
        buildList {
            val first = validStopCoords.firstOrNull()?.second
            if (first != null &&
                abs(first.latitude - DEPOT_LAT_LNG.latitude) < 0.6 &&
                abs(first.longitude - DEPOT_LAT_LNG.longitude) < 0.6
            ) {
                add(DEPOT_LAT_LNG)
            }
            validStopCoords.forEach { (_, latLng) -> add(latLng) }
        }
    }
    val optimizedPolylinePoints = remember(optimizedStopCoords) {
        buildList {
            val first = optimizedStopCoords.firstOrNull()?.second
            if (first != null &&
                abs(first.latitude - DEPOT_LAT_LNG.latitude) < 0.6 &&
                abs(first.longitude - DEPOT_LAT_LNG.longitude) < 0.6
            ) {
                add(DEPOT_LAT_LNG)
            }
            optimizedStopCoords.forEach { (_, latLng) -> add(latLng) }
        }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = mapType,
            isMyLocationEnabled = hasLocationPermission
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = true,
            compassEnabled = true,
            myLocationButtonEnabled = hasLocationPermission,
            mapToolbarEnabled = false
        ),
        onMapLoaded = onMapLoaded
    ) {
        // 1. Rainbow Pools Depot Marker (only if nearby or empty)
        val showDepot = validStopCoords.isEmpty() || (
            abs(validStopCoords.first().second.latitude - DEPOT_LAT_LNG.latitude) < 0.6 &&
                abs(validStopCoords.first().second.longitude - DEPOT_LAT_LNG.longitude) < 0.6
            )
        if (showDepot) {
            val depotState = remember { MarkerState(position = DEPOT_LAT_LNG) }
            MarkerComposable(
                state = depotState,
                title = "Rainbow Pools HQ Depot",
                snippet = "5350 Bogdonoff Dr, Seffner, FL"
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0B2562),
                    border = BorderStroke(2.dp, Color.White),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.HomeWork,
                            contentDescription = "Depot",
                            tint = Color(0xFFF5BD02),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 2. Planned Route Sequence Polyline
        if (routePolylinePoints.size >= 2) {
            Polyline(
                points = routePolylinePoints,
                color = Color(0xFF38BDF8),
                width = 9f,
                startCap = RoundCap(),
                endCap = RoundCap()
            )
        }

        // 2b. Optimized Pathing Comparison Polyline (Nearest-Neighbor + 2-Opt TSP)
        if (optimizedPolylinePoints.size >= 2) {
            Polyline(
                points = optimizedPolylinePoints,
                color = Color(0xFFF59E0B),
                width = 8f,
                zIndex = 2f,
                startCap = RoundCap(),
                endCap = RoundCap(),
                pattern = listOf(Dash(22f), Gap(12f))
            )
        }

        // 3. Live Technician Breadcrumb Trail (if GPS tracking active)
        if (trackingState.waypoints.size >= 2) {
            Polyline(
                points = trackingState.waypoints.map { LatLng(it.latitude, it.longitude) },
                color = Color(0xFF16A34A),
                width = 7f,
                startCap = RoundCap(),
                endCap = RoundCap()
            )
        }

        // 4. Live Technician Truck Pin (when GPS tracking active)
        if (trackingState.isTracking) {
            val truckPos = LatLng(trackingState.currentLat, trackingState.currentLng)
            val truckState = remember(truckPos) { MarkerState(position = truckPos) }
            MarkerComposable(
                keys = arrayOf<Any>("tech_truck", truckPos.latitude, truckPos.longitude),
                state = truckState,
                title = "${trackingState.technicianName} (Live)",
                snippet = "${trackingState.currentSpeedMph.toInt()} mph • ${"%.1f".format(trackingState.totalDistanceMiles)} mi"
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF16A34A),
                    border = BorderStroke(2.5.dp, Color.White),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Technician Truck",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 5. All Scheduled Customer Stop Markers
        validStopCoords.forEachIndexed { index, (customer, latLng) ->
            val isSelected = customer.id == selectedStopId
            val theme = getCustomerVisualTheme(customer)
            val markerState = remember(customer.id, latLng.latitude, latLng.longitude) {
                MarkerState(position = latLng)
            }

            MarkerComposable(
                keys = arrayOf<Any>(customer.id, index, isSelected, latLng.latitude, latLng.longitude),
                state = markerState,
                title = "#${index + 1} ${customer.name}",
                snippet = "${customer.address} • ${customer.poolType}",
                onClick = {
                    onStopSelected(customer)
                    false
                }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 38.dp else 32.dp)
                            .shadow(if (isSelected) 6.dp else 3.dp, CircleShape)
                            .clip(CircleShape)
                            .background(if (isSelected) Color(0xFF0B2562) else theme.primaryColor)
                            .border(
                                width = if (isSelected) 3.dp else 2.dp,
                                color = if (isSelected) Color(0xFFF5BD02) else Color.White,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = if (isSelected) 15.sp else 13.sp
                        )
                    }
                    // Pin pointer tail
                    Box(
                        modifier = Modifier
                            .size(width = 8.dp, height = 5.dp)
                            .background(
                                if (isSelected) Color(0xFFF5BD02) else theme.primaryColor,
                                RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                            )
                    )
                }
            }
        }
    }
}

private fun resolveSafeLatLng(customer: Customer, index: Int): LatLng {
    return if (customer.latitude == 0.0 && customer.longitude == 0.0) {
        LatLng(
            DEPOT_LAT_LNG.latitude + (index * 0.012 - 0.018),
            DEPOT_LAT_LNG.longitude + ((index % 3) * 0.014 - 0.014)
        )
    } else {
        LatLng(customer.latitude, customer.longitude)
    }
}
