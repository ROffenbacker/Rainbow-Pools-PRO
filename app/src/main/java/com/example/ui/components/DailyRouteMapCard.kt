package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.BuildConfig
import com.example.R
import com.example.data.model.Customer
import com.example.service.RouteTrackingState
import com.example.ui.screens.getCustomerVisualTheme
import com.example.util.EtaSource
import com.example.util.RouteEtaResult
import com.example.util.RouteEtaService
import com.example.util.RouteOptimizer
import com.example.util.StopEtaInfo
import com.example.util.TrafficCondition
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.android.gms.tasks.CancellationTokenSource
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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

private val DEPOT_LAT_LNG = LatLng(27.9897, -82.2789)

private data class ActiveCustomerMarker(
    val customer: Customer,
    val latLng: LatLng,
    val serviceDay: String,
    val stopNumber: Int,
    val isSelectedDayStop: Boolean
)

internal fun hasValidCoordinates(customer: Customer): Boolean {
    val lat = customer.latitude
    val lon = customer.longitude
    return lat.isFinite() && lon.isFinite() &&
        !(lat == 0.0 && lon == 0.0) &&
        lat in -85.0..85.0 && lon in -180.0..180.0
}

private fun resolveServiceDay(customer: Customer, fallbackDay: String): String {
    return customer.serviceDayOfWeek.trim().ifBlank { fallbackDay.trim().ifBlank { "Monday" } }
}

private fun dayAccentColor(day: String): Color {
    return when (day.trim().take(3).lowercase(Locale.US)) {
        "mon" -> Color(0xFF0284C7) // Sky Blue
        "tue" -> Color(0xFF0D9488) // Teal
        "wed" -> Color(0xFF7C3AED) // Violet
        "thu" -> Color(0xFFD97706) // Amber
        "fri" -> Color(0xFFE11D48) // Rose
        "sat" -> Color(0xFF16A34A) // Emerald
        else -> Color(0xFF475569)  // Slate
    }
}

internal fun computeStopNumberMap(
    customers: List<Customer>,
    fallbackDay: String,
    selectedDayStops: List<Customer> = emptyList()
): Map<String, Int> {
    val result = mutableMapOf<String, Int>()
    customers
        .groupBy { resolveServiceDay(it, fallbackDay).lowercase(Locale.US) }
        .values
        .forEach { dayGroup ->
            val sorted = dayGroup.sortedWith(
                compareBy<Customer>(
                    { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                    { it.name.lowercase(Locale.US) },
                    { it.id }
                )
            )
            val hasDuplicateOrInvalidOrder = sorted.any { it.stopOrder <= 0 } ||
                sorted.map { it.stopOrder }.distinct().size != sorted.size
            sorted.forEachIndexed { idx, cust ->
                result[cust.id] = if (hasDuplicateOrInvalidOrder) {
                    idx + 1
                } else {
                    cust.stopOrder
                }
            }
        }
    // Always number the active selected-day stops sequentially 1..N in plotted route order
    // so pins match the Daily Route list and never display duplicate #1 markers.
    selectedDayStops.forEachIndexed { idx, cust ->
        result[cust.id] = idx + 1
    }
    return result
}

private object RouteMapTileSessionCache {
    @Volatile
    var googleTilesTimedOut: Boolean = false

    @Volatile
    var googleTilesVerifiedLoaded: Boolean = false
}

private fun trafficAccentColor(condition: TrafficCondition): Color {
    return when (condition) {
        TrafficCondition.LIGHT -> Color(0xFF16A34A)
        TrafficCondition.MODERATE -> Color(0xFFD97706)
        TrafficCondition.HEAVY -> Color(0xFFDC2626)
        TrafficCondition.UNKNOWN -> Color(0xFF0284C7)
    }
}

private fun trafficShortLabel(stopEta: StopEtaInfo): String {
    if (!stopEta.isFromLiveTraffic) return "Est."
    return when (stopEta.trafficCondition) {
        TrafficCondition.HEAVY -> if (stopEta.legTrafficDelayMinutes > 0) "+${stopEta.legTrafficDelayMinutes}m heavy" else "Heavy"
        TrafficCondition.MODERATE -> if (stopEta.legTrafficDelayMinutes > 0) "+${stopEta.legTrafficDelayMinutes}m traffic" else "Moderate"
        TrafficCondition.LIGHT -> "Clear"
        TrafficCondition.UNKNOWN -> "Est."
    }
}

private fun formatDriveDurationCompact(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(1)
    return if (safe >= 60) {
        val h = safe / 60
        val m = safe % 60
        if (m == 0) "${h}h" else "${h}h ${m}m"
    } else {
        "${safe}m"
    }
}

@Composable
fun DailyRouteMapCard(
    selectedDay: String,
    stops: List<Customer>,
    trackingState: RouteTrackingState,
    onSelectCustomerProfile: (Customer) -> Unit,
    onStartService: (Customer) -> Unit,
    modifier: Modifier = Modifier,
    allCustomers: List<Customer> = emptyList(),
    completedCustomerIds: Set<String> = emptySet(),
    onEtaResultChanged: ((RouteEtaResult?) -> Unit)? = null,
    onOptimizeRoute: (() -> Unit)? = null,
    onMoveStopUp: ((Customer) -> Unit)? = null,
    onMoveStopDown: ((Customer) -> Unit)? = null,
    onReassignDay: ((Customer) -> Unit)? = null,
    schedulingTitle: String? = null,
    startLat: Double = DEPOT_LAT_LNG.latitude,
    startLon: Double = DEPOT_LAT_LNG.longitude,
    startLabel: String = "HQ Depot",
    startAddress: String = "5350 Bogdonoff Dr, Seffner, FL",
    fillMaxHeight: Boolean = false
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    val startLatLng = remember(startLat, startLon) {
        val safeLat = startLat.takeIf { it.isFinite() && it != 0.0 } ?: DEPOT_LAT_LNG.latitude
        val safeLon = startLon.takeIf { it.isFinite() && it != 0.0 } ?: DEPOT_LAT_LNG.longitude
        LatLng(safeLat, safeLon)
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var liveGpsOrigin by remember { mutableStateOf<LatLng?>(null) }
    var etaRefreshCounter by remember { mutableIntStateOf(0) }
    var routeEtaResult by remember { mutableStateOf<RouteEtaResult?>(null) }
    var isLoadingEtas by remember { mutableStateOf(false) }

    val etaLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            etaRefreshCounter += 1
        }
    }

    // Fetch current GPS coordinates whenever permission is granted or user refreshes ETAs
    DisposableEffect(context, hasLocationPermission, etaRefreshCounter) {
        val tokenSource = CancellationTokenSource()
        if (hasLocationPermission) {
            try {
                val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                fusedClient.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null && RouteEtaService.hasUsableCoordinates(loc.latitude, loc.longitude)) {
                        liveGpsOrigin = LatLng(loc.latitude, loc.longitude)
                    }
                }
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                    .addOnSuccessListener { loc ->
                        if (loc != null && RouteEtaService.hasUsableCoordinates(loc.latitude, loc.longitude)) {
                            liveGpsOrigin = LatLng(loc.latitude, loc.longitude)
                        }
                    }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        onDispose {
            tokenSource.cancel()
        }
    }

    val etaOriginIsLiveGps = remember(trackingState.isTracking, trackingState.lastUpdatedMillis, liveGpsOrigin) {
        (trackingState.isTracking && trackingState.lastUpdatedMillis > 0L) || liveGpsOrigin != null
    }
    val etaOriginLatLng = remember(
        trackingState.isTracking,
        trackingState.lastUpdatedMillis,
        trackingState.currentLat,
        trackingState.currentLng,
        liveGpsOrigin,
        startLatLng
    ) {
        when {
            trackingState.isTracking && trackingState.lastUpdatedMillis > 0L &&
                RouteEtaService.hasUsableCoordinates(trackingState.currentLat, trackingState.currentLng) ->
                LatLng(trackingState.currentLat, trackingState.currentLng)
            else -> liveGpsOrigin ?: startLatLng
        }
    }
    val liveGpsOriginLabel = stringResource(R.string.route_eta_origin_gps)
    val etaOriginLabel = if (etaOriginIsLiveGps) liveGpsOriginLabel else startLabel

    // Default to Google Maps Satellite view
    var mapType by remember { mutableStateOf(MapType.SATELLITE) }
    val activeStops = remember(stops) { stops.filter { it.isActive } }
    val hasAnyActiveCustomer = allCustomers.any { it.isActive }
    var showAllActiveStops by remember(selectedDay, activeStops.size, hasAnyActiveCustomer) {
        mutableStateOf(activeStops.isEmpty() && hasAnyActiveCustomer)
    }

    val activeAllCustomers = remember(allCustomers) {
        allCustomers.filter { it.isActive }.sortedWith(compareBy({ it.serviceDayOfWeek }, { it.stopOrder }))
    }

    val allActiveSource = remember(activeAllCustomers, activeStops) {
        val merged = linkedMapOf<String, Customer>()
        activeAllCustomers.forEach { merged[it.id] = it }
        activeStops.forEach { merged.putIfAbsent(it.id, it) }
        merged.values.toList()
    }

    val stopNumberByCustomerId = remember(allActiveSource, selectedDay, activeStops) {
        computeStopNumberMap(allActiveSource, selectedDay, activeStops)
    }

    val displayedStops = remember(activeStops, activeAllCustomers, showAllActiveStops) {
        if (showAllActiveStops && activeAllCustomers.isNotEmpty()) {
            activeAllCustomers
        } else {
            activeStops
        }
    }

    val selectedDayStopIds = remember(activeStops) { activeStops.map { it.id }.toSet() }

    // Dynamically plot ALL active customers that have valid coordinates; render selected-day stops on top
    val allActiveMarkers = remember(allActiveSource, selectedDay, selectedDayStopIds, showAllActiveStops, stopNumberByCustomerId) {
        allActiveSource
            .filter { hasValidCoordinates(it) }
            .map { cust ->
                ActiveCustomerMarker(
                    customer = cust,
                    latLng = LatLng(cust.latitude, cust.longitude),
                    serviceDay = resolveServiceDay(cust, selectedDay),
                    stopNumber = stopNumberByCustomerId[cust.id] ?: cust.stopOrder.takeIf { it > 0 } ?: 1,
                    isSelectedDayStop = showAllActiveStops || cust.id in selectedDayStopIds
                )
            }
            .sortedBy { if (it.isSelectedDayStop) 1 else 0 }
    }

    var selectedStopIdState by remember(selectedDay) { mutableStateOf<String?>(null) }
    val selectedStop = remember(displayedStops, allActiveSource, selectedStopIdState) {
        selectedStopIdState?.let { id ->
            displayedStops.find { it.id == id } ?: allActiveSource.find { it.id == id }
        }
    }
    var isMapLoaded by remember { mutableStateOf(RouteMapTileSessionCache.googleTilesVerifiedLoaded) }
    var showTileLoadingPill by remember { mutableStateOf(false) }
    var preferBuiltInTileMap by remember { mutableStateOf(!RouteMapTileSessionCache.googleTilesVerifiedLoaded) }
    var showFullscreenMap by remember { mutableStateOf(false) }
    var mapWidthPx by remember { mutableIntStateOf(0) }
    var mapHeightPx by remember { mutableIntStateOf(0) }
    var fallbackResetSignal by remember { mutableIntStateOf(0) }

    val validStopCoords = remember(displayedStops) {
        displayedStops
            .filter { hasValidCoordinates(it) }
            .map { cust -> cust to LatLng(cust.latitude, cust.longitude) }
    }
    val routeStopCoords = remember(validStopCoords, showAllActiveStops, activeStops) {
        if (!showAllActiveStops && activeStops.isNotEmpty()) validStopCoords else emptyList()
    }

    val routeOptimization = remember(displayedStops, startLatLng) {
        RouteOptimizer.optimizeRoute(
            startLatLng.latitude,
            startLatLng.longitude,
            displayedStops
        )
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
        routeOptimization.orderedCustomers
            .filter { hasValidCoordinates(it) }
            .mapNotNull { cust ->
                val ll = coordMap[cust.id] ?: LatLng(cust.latitude, cust.longitude)
                cust to ll
            }
    }

    var fallbackFocusLatLng by remember(selectedDay) { mutableStateOf<LatLng?>(null) }

    val etaOriginBucketLat = remember(etaOriginLatLng) { (etaOriginLatLng.latitude * 1000.0).roundToInt() }
    val etaOriginBucketLon = remember(etaOriginLatLng) { (etaOriginLatLng.longitude * 1000.0).roundToInt() }
    val activeStopEtaSignature = remember(activeStops, completedCustomerIds) {
        activeStops.joinToString(",") { "${it.id}:${it.latitude}:${it.longitude}:${it.id in completedCustomerIds}" }
    }

    // Fetch live Google Maps traffic-aware ETAs anchored at live GPS (or route start depot)
    LaunchedEffect(
        selectedDay,
        activeStopEtaSignature,
        etaOriginBucketLat,
        etaOriginBucketLon,
        etaOriginIsLiveGps,
        etaRefreshCounter
    ) {
        if (activeStops.isEmpty()) {
            routeEtaResult = null
            onEtaResultChanged?.invoke(null)
            isLoadingEtas = false
            return@LaunchedEffect
        }
        isLoadingEtas = true
        val fetched = RouteEtaService.fetchRouteEtas(
            originLat = etaOriginLatLng.latitude,
            originLon = etaOriginLatLng.longitude,
            originLabel = etaOriginLabel,
            originIsLiveGps = etaOriginIsLiveGps,
            stops = activeStops,
            completedCustomerIds = completedCustomerIds,
            stopNumbersById = stopNumberByCustomerId,
            forceRefresh = etaRefreshCounter > 0
        )
        routeEtaResult = fetched
        onEtaResultChanged?.invoke(fetched)
        isLoadingEtas = false
    }

    val stopEtasByCustomerId = routeEtaResult?.stopEtasByCustomerId ?: emptyMap()

    val isPlaceholderApiKey = remember {
        RouteEtaService.resolveMapsApiKey().isBlank()
    }

    val isPlayServicesAvailable = remember(context) {
        try {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    val canAttemptGoogleSdk = !isPlaceholderApiKey && isPlayServicesAvailable

    // Watchdog: if live Google Maps tiles don't load within 3.5s, remember this session-wide
    // and switch automatically to our cached zero-key Satellite/Street tile map.
    LaunchedEffect(canAttemptGoogleSdk, preferBuiltInTileMap) {
        if (canAttemptGoogleSdk && !preferBuiltInTileMap && !RouteMapTileSessionCache.googleTilesTimedOut) {
            if (!isMapLoaded) {
                showTileLoadingPill = true
                delay(3500L)
                showTileLoadingPill = false
                if (!isMapLoaded) {
                    RouteMapTileSessionCache.googleTilesTimedOut = true
                    preferBuiltInTileMap = true
                }
            }
        } else {
            showTileLoadingPill = false
        }
    }

    val cameraFitCoords = remember(allActiveMarkers, validStopCoords) {
        if (allActiveMarkers.isNotEmpty()) allActiveMarkers.map { it.latLng } else validStopCoords.map { it.second }
    }
    val initialCenter = cameraFitCoords.firstOrNull() ?: startLatLng
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialCenter, 12.5f)
    }

    fun fitCameraToStops(state: CameraPositionState, widthPx: Int, heightPx: Int, animateCamera: Boolean = true) {
        scope.launch {
            try {
                val update = if (cameraFitCoords.isEmpty()) {
                    CameraUpdateFactory.newLatLngZoom(startLatLng, 12.5f)
                } else if (cameraFitCoords.size == 1) {
                    CameraUpdateFactory.newLatLngZoom(cameraFitCoords.first(), 15.5f)
                } else {
                    val builder = LatLngBounds.Builder()
                    cameraFitCoords.forEach { latLng -> builder.include(latLng) }
                    val first = cameraFitCoords.first()
                    if (abs(first.latitude - startLatLng.latitude) < 0.6 &&
                        abs(first.longitude - startLatLng.longitude) < 0.6
                    ) {
                        builder.include(startLatLng)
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
                    val target = cameraFitCoords.firstOrNull() ?: startLatLng
                    state.move(CameraUpdateFactory.newLatLngZoom(target, 12.5f))
                } catch (_: Exception) {
                }
            }
        }
    }

    var lastAutoFittedRouteKey by remember { mutableStateOf("") }
    val autoFitRouteKey = remember(selectedDay, showAllActiveStops, startLatLng, allActiveMarkers) {
        "$selectedDay|$showAllActiveStops|${startLatLng.latitude},${startLatLng.longitude}|${allActiveMarkers.joinToString(",") { it.customer.id }}"
    }

    LaunchedEffect(autoFitRouteKey, isMapLoaded, mapWidthPx, mapHeightPx, preferBuiltInTileMap) {
        if (canAttemptGoogleSdk && !preferBuiltInTileMap && mapWidthPx > 0 && mapHeightPx > 0 && lastAutoFittedRouteKey != autoFitRouteKey) {
            lastAutoFittedRouteKey = autoFitRouteKey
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
        shape = RoundedCornerShape(if (fillMaxHeight) 16.dp else 18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_route_map_card")
    ) {
        Column(modifier = if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            // Map Header Controls Bar (2-tier clean layout so titles never clip on 360dp phones)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.30f else 0.42f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Map,
                                    contentDescription = "Route Map",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    showAllActiveStops -> "All Active Routes Map"
                                    !schedulingTitle.isNullOrBlank() -> schedulingTitle
                                    else -> "$selectedDay Route Map"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleText = when {
                                activeStops.isEmpty() && showAllActiveStops && displayedStops.isNotEmpty() ->
                                    "No $selectedDay stops • Showing all ${displayedStops.size} active pools"
                                displayedStops.isEmpty() && allActiveMarkers.isEmpty() -> "No stops scheduled"
                                !showAllActiveStops && allActiveMarkers.size > validStopCoords.size ->
                                    "${displayedStops.size} day stops • ${allActiveMarkers.size} active pools • $mapModeSubtitle"
                                else -> "${displayedStops.size} stop markers • $mapModeSubtitle"
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (useFallbackVectorMap) {
                                    fallbackFocusLatLng = null
                                    fallbackResetSignal += 1
                                } else {
                                    fitCameraToStops(cameraPositionState, mapWidthPx, mapHeightPx)
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomOutMap,
                                contentDescription = "Fit All Stops",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { showFullscreenMap = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("expand_route_map_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Expand Map",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Compact Map Layer & Scope Pills Row (scrollable, 48dp accessible touch targets without double padding)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                ) {
                    if (activeAllCustomers.isNotEmpty() && activeAllCustomers.size != stops.size) {
                        Surface(
                            onClick = { showAllActiveStops = !showAllActiveStops },
                            shape = RoundedCornerShape(9.dp),
                            color = if (showAllActiveStops) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (showAllActiveStops) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(32.dp)
                                .testTag("map_scope_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = if (showAllActiveStops) "All (${activeAllCustomers.size})" else "Day (${stops.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (showAllActiveStops) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = nextMapType,
                        shape = RoundedCornerShape(9.dp),
                        color = if (isSatelliteView) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSatelliteView) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(32.dp)
                            .testTag("map_type_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = "Toggle Satellite",
                                tint = if (isSatelliteView) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = mapToggleChipText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (isSatelliteView) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (canAttemptGoogleSdk) {
                        Surface(
                            onClick = {
                                preferBuiltInTileMap = !preferBuiltInTileMap
                                if (!preferBuiltInTileMap) {
                                    isMapLoaded = false
                                }
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(32.dp)
                                .testTag("map_render_mode_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = if (preferBuiltInTileMap) "SDK" else "Tiles",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            // Embedded Route Map (Live GoogleMap SDK, or Tile-Backed Geo-Projected Map)
            val mapBoxModifier = if (fillMaxHeight) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(360.dp)
            }
            Box(
                modifier = mapBoxModifier
                    .onSizeChanged {
                        mapWidthPx = it.width
                        mapHeightPx = it.height
                    }
                    .testTag("google_route_map_container")
            ) {
                if (useFallbackVectorMap) {
                    InteractiveRouteFallbackCanvas(
                        allActiveMarkers = allActiveMarkers,
                        routeStopCoords = routeStopCoords,
                        optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity && !showAllActiveStops) optimizedStopCoords else emptyList(),
                        selectedStopId = selectedStop?.id,
                        focusedLatLng = fallbackFocusLatLng,
                        trackingState = trackingState,
                        liveOriginLatLng = if (etaOriginIsLiveGps) etaOriginLatLng else null,
                        stopEtasByCustomerId = stopEtasByCustomerId,
                        completedCustomerIds = completedCustomerIds,
                        mapType = mapType,
                        resetSignal = fallbackResetSignal,
                        allowDragPan = true,
                        viewportKey = "$selectedDay|$showAllActiveStops",
                        startLatLng = startLatLng,
                        startLabel = startLabel,
                        onStopSelected = { customer -> selectedStopIdState = customer.id },
                        onDismissSelection = { selectedStopIdState = null },
                        onResetView = {
                            fallbackFocusLatLng = null
                            fallbackResetSignal += 1
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("fallback_route_map_canvas")
                    )
                } else {
                    RouteGoogleMapContent(
                        cameraPositionState = cameraPositionState,
                        mapType = mapType,
                        hasLocationPermission = hasLocationPermission,
                        allActiveMarkers = allActiveMarkers,
                        routeStopCoords = routeStopCoords,
                        optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity && !showAllActiveStops) optimizedStopCoords else emptyList(),
                        selectedStopId = selectedStop?.id,
                        trackingState = trackingState,
                        stopEtasByCustomerId = stopEtasByCustomerId,
                        completedCustomerIds = completedCustomerIds,
                        startLatLng = startLatLng,
                        startLabel = startLabel,
                        startAddress = startAddress,
                        onMapLoaded = {
                            RouteMapTileSessionCache.googleTilesVerifiedLoaded = true
                            RouteMapTileSessionCache.googleTilesTimedOut = false
                            isMapLoaded = true
                            showTileLoadingPill = false
                        },
                        onStopSelected = { customer ->
                            selectedStopIdState = customer.id
                            val match = allActiveMarkers.find { it.customer.id == customer.id }?.latLng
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

                // When fillMaxHeight = true (Maps tab), overlay selected stop details inside the map viewport
                // so tapping a pin never shrinks or cuts off the map canvas.
                if (fillMaxHeight) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedStop != null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        selectedStop?.let { stop ->
                            val rawIdx = displayedStops.indexOfFirst { it.id == stop.id }
                            val isOnSelectedDay = rawIdx >= 0 && !showAllActiveStops
                            val stopZeroIdx = rawIdx.coerceAtLeast(0)
                            val stopNumber = stopNumberByCustomerId[stop.id] ?: stop.stopOrder.takeIf { it > 0 } ?: (stopZeroIdx + 1)
                            val stopServiceDay = resolveServiceDay(stop, selectedDay)
                            val optimizedRank = routeOptimization.orderedCustomers.indexOfFirst { it.id == stop.id }.takeIf { it >= 0 }?.plus(1)
                            val prevCoord = if (stopZeroIdx == 0) etaOriginLatLng else validStopCoords.getOrNull(stopZeroIdx - 1)?.second ?: startLatLng
                            val currCoord = allActiveMarkers.find { it.customer.id == stop.id }?.latLng ?: resolveSafeLatLng(stop, stopZeroIdx)
                            val legMiles = RouteOptimizer.calculateDistanceMiles(
                                prevCoord.latitude,
                                prevCoord.longitude,
                                currCoord.latitude,
                                currCoord.longitude
                            )
                            val legMinutes = (legMiles * 2.4).roundToInt().coerceAtLeast(1)
                            val showSchedulingControls = isOnSelectedDay &&
                                (onMoveStopUp != null || onMoveStopDown != null || onReassignDay != null)

                            SelectedStopDetailDrawer(
                                stop = stop,
                                stopZeroIdx = stopZeroIdx,
                                stopIdx = stopNumber,
                                serviceDay = stopServiceDay,
                                isOnSelectedDay = isOnSelectedDay,
                                legMiles = legMiles,
                                legMinutes = legMinutes,
                                stopEta = stopEtasByCustomerId[stop.id],
                                isCompleted = stop.id in completedCustomerIds,
                                originLabel = etaOriginLabel,
                                optimizedRank = if (isOnSelectedDay && hasOptimizationOpportunity && optimizedRank != null && optimizedRank != stopNumber) optimizedRank else null,
                                showSchedulingControls = showSchedulingControls,
                                totalDisplayedStops = displayedStops.size,
                                isOverlayCard = true,
                                onDismiss = { selectedStopIdState = null },
                                onSelectCustomerProfile = { onSelectCustomerProfile(stop) },
                                onStartService = { onStartService(stop) },
                                onMoveStopUp = onMoveStopUp?.let { cb -> { cb(stop) } },
                                onMoveStopDown = onMoveStopDown?.let { cb -> { cb(stop) } },
                                onReassignDay = onReassignDay?.let { cb -> { cb(stop) } }
                            )
                        }
                    }
                }
            }

            // Route Live Traffic ETA Summary, Origin & Scheduling Action Strip
            if (displayedStops.isNotEmpty()) {
                val etaSummary = routeEtaResult
                val overallTrafficColor = when {
                    etaSummary == null -> MaterialTheme.colorScheme.primary
                    !etaSummary.source.isLiveTraffic -> MaterialTheme.colorScheme.primary
                    etaSummary.totalTrafficDelayMinutes >= 10 -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                    etaSummary.totalTrafficDelayMinutes >= 4 -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                    else -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                }
                val liveGpsBg = if (isDark) Color(0xFF0E2F1E) else Color(0xFFDCFCE7)
                val liveGpsFg = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                val optActiveBg = MaterialTheme.colorScheme.primaryContainer
                val optActiveFg = MaterialTheme.colorScheme.onPrimaryContainer

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.30f else 0.42f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_route_summary_bar")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isLoadingEtas) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(overallTrafficColor)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                val etaHeadline = when {
                                    isLoadingEtas -> stringResource(R.string.route_eta_calculating)
                                    etaSummary != null && etaSummary.orderedStopEtas.isNotEmpty() -> {
                                        val driveStr = formatDriveDurationCompact(etaSummary.totalRemainingDriveMinutes)
                                        val delayPart = if (etaSummary.source.isLiveTraffic && etaSummary.totalTrafficDelayMinutes > 0) {
                                            " (+${etaSummary.totalTrafficDelayMinutes}m traffic)"
                                        } else ""
                                        val finishPart = etaSummary.formattedFinalEta?.let { " • End ~$it" } ?: ""
                                        val sourceTag = when (etaSummary.source) {
                                            EtaSource.GOOGLE_ROUTES_TRAFFIC, EtaSource.GOOGLE_DIRECTIONS_TRAFFIC ->
                                                stringResource(R.string.route_eta_live_traffic)
                                            EtaSource.GPS_ESTIMATE_NO_KEY ->
                                                stringResource(R.string.route_eta_estimated_no_key)
                                            EtaSource.GPS_ESTIMATE_OFFLINE ->
                                                stringResource(R.string.route_eta_estimated_offline)
                                        }
                                        "$sourceTag • $driveStr$delayPart$finishPart"
                                    }
                                    completedCustomerIds.isNotEmpty() && activeStops.all { it.id in completedCustomerIds } ->
                                        "All ${activeStops.size} stops completed"
                                    else -> "${displayedStops.size} ${if (displayedStops.size == 1) "Stop" else "Stops"} • $selectedDay"
                                }
                                Text(
                                    text = etaHeadline,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("map_eta_summary_text")
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!hasLocationPermission) {
                                    Surface(
                                        onClick = {
                                            etaLocationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .height(28.dp)
                                            .testTag("map_enable_gps_eta_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.GpsFixed,
                                                contentDescription = stringResource(R.string.route_eta_use_gps),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.route_eta_use_gps),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (etaOriginIsLiveGps) liveGpsBg else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (etaOriginIsLiveGps) liveGpsFg.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 7.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.GpsFixed,
                                                contentDescription = etaOriginLabel,
                                                tint = if (etaOriginIsLiveGps) liveGpsFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = if (etaOriginIsLiveGps) "GPS" else "Depot",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = if (etaOriginIsLiveGps) liveGpsFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { etaRefreshCounter += 1 },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("map_refresh_eta_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.route_eta_refresh),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (hasOptimizationOpportunity && !showAllActiveStops) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp)
                            ) {
                                Surface(
                                    onClick = { showOptimizedPreview = !showOptimizedPreview },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (showOptimizedPreview) optActiveBg else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (showOptimizedPreview) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(30.dp)
                                        .testTag("map_preview_optimized_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AltRoute,
                                            contentDescription = "Toggle Optimized Path",
                                            tint = if (showOptimizedPreview) optActiveFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (showOptimizedPreview) "Opt Path On" else "Opt Path",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = if (showOptimizedPreview) optActiveFg else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                if (onOptimizeRoute != null) {
                                    Surface(
                                        onClick = onOptimizeRoute,
                                        shape = RoundedCornerShape(9.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .height(30.dp)
                                            .testTag("map_optimize_route_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AltRoute,
                                                contentDescription = "Optimize Route",
                                                tint = Color(0xFFF5BD02),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "-${routeOptimization.savingsDistanceMiles} mi",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Stop Quick-Jump Strip with Live Traffic ETAs (1-tap camera pan to any marker)
            if (displayedStops.isNotEmpty()) {
                val doneBg = if (isDark) Color(0xFF0E2F1E) else Color(0xFFECFDF5)
                val doneFg = if (isDark) Color(0xFF4ADE80) else Color(0xFF059669)
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        itemsIndexed(displayedStops) { index, cust ->
                            val isSelected = selectedStop?.id == cust.id
                            val isCompleted = cust.id in completedCustomerIds
                            val stopEta = stopEtasByCustomerId[cust.id]
                            val theme = getCustomerVisualTheme(
                                cust,
                                isDark,
                                com.example.ui.theme.LocalAppThemeMode.current
                            )
                            val chipStopNum = stopNumberByCustomerId[cust.id] ?: cust.stopOrder.takeIf { it > 0 } ?: (index + 1)
                            val chipDay = resolveServiceDay(cust, selectedDay).take(3)
                            Surface(
                                onClick = {
                                    selectedStopIdState = if (isSelected) null else cust.id
                                    val target = allActiveMarkers.find { it.customer.id == cust.id }?.latLng
                                        ?: validStopCoords.find { it.first.id == cust.id }?.second
                                    if (target != null) {
                                        if (useFallbackVectorMap) {
                                            fallbackFocusLatLng = target
                                        } else {
                                            scope.launch {
                                                cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 15f))
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = when {
                                    isSelected -> theme.primaryColor
                                    isCompleted -> doneBg
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.45f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isSelected -> theme.primaryColor
                                        isCompleted -> doneFg.copy(alpha = 0.45f)
                                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(34.dp)
                                    .testTag("map_stop_eta_chip_${cust.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = if (showAllActiveStops) "$chipDay #$chipStopNum" else "#$chipStopNum",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Black,
                                        color = if (isSelected) Color.White else if (isCompleted) doneFg else theme.primaryColor
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = cust.name.split(" ").firstOrNull() ?: cust.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (isCompleted) {
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = stringResource(R.string.route_eta_done),
                                            tint = if (isSelected) Color.White else doneFg,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    } else if (stopEta != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) Color(0xFFFDE047)
                                                    else trafficAccentColor(stopEta.trafficCondition)
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stopEta.formattedEta,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) Color(0xFFE0F2FE) else MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Embedded Selected Stop Info & Route Scheduling Drawer (for scrollable cards)
            if (!fillMaxHeight) {
                AnimatedVisibility(visible = selectedStop != null) {
                    selectedStop?.let { stop ->
                        val rawIdx = displayedStops.indexOfFirst { it.id == stop.id }
                        val isOnSelectedDay = rawIdx >= 0 && !showAllActiveStops
                        val stopZeroIdx = rawIdx.coerceAtLeast(0)
                        val stopNumber = stopNumberByCustomerId[stop.id] ?: stop.stopOrder.takeIf { it > 0 } ?: (stopZeroIdx + 1)
                        val stopServiceDay = resolveServiceDay(stop, selectedDay)
                        val optimizedRank = routeOptimization.orderedCustomers.indexOfFirst { it.id == stop.id }.takeIf { it >= 0 }?.plus(1)
                        val prevCoord = if (stopZeroIdx == 0) etaOriginLatLng else validStopCoords.getOrNull(stopZeroIdx - 1)?.second ?: startLatLng
                        val currCoord = allActiveMarkers.find { it.customer.id == stop.id }?.latLng ?: resolveSafeLatLng(stop, stopZeroIdx)
                        val legMiles = RouteOptimizer.calculateDistanceMiles(
                            prevCoord.latitude,
                            prevCoord.longitude,
                            currCoord.latitude,
                            currCoord.longitude
                        )
                        val legMinutes = (legMiles * 2.4).roundToInt().coerceAtLeast(1)
                        val showSchedulingControls = isOnSelectedDay &&
                            (onMoveStopUp != null || onMoveStopDown != null || onReassignDay != null)

                        SelectedStopDetailDrawer(
                            stop = stop,
                            stopZeroIdx = stopZeroIdx,
                            stopIdx = stopNumber,
                            serviceDay = stopServiceDay,
                            isOnSelectedDay = isOnSelectedDay,
                            legMiles = legMiles,
                            legMinutes = legMinutes,
                            stopEta = stopEtasByCustomerId[stop.id],
                            isCompleted = stop.id in completedCustomerIds,
                            originLabel = etaOriginLabel,
                            optimizedRank = if (isOnSelectedDay && hasOptimizationOpportunity && optimizedRank != null && optimizedRank != stopNumber) optimizedRank else null,
                            showSchedulingControls = showSchedulingControls,
                            totalDisplayedStops = displayedStops.size,
                            isOverlayCard = false,
                            onDismiss = { selectedStopIdState = null },
                            onSelectCustomerProfile = { onSelectCustomerProfile(stop) },
                            onStartService = { onStartService(stop) },
                            onMoveStopUp = onMoveStopUp?.let { cb -> { cb(stop) } },
                            onMoveStopDown = onMoveStopDown?.let { cb -> { cb(stop) } },
                            onReassignDay = onReassignDay?.let { cb -> { cb(stop) } }
                        )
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
                    // Fullscreen Top Bar (cleanly avoids overflow on 360dp phones)
                    Surface(
                        color = com.example.ui.theme.resolveCardHeroGradientColors(
                            com.example.ui.theme.LocalAppThemeMode.current,
                            com.example.ui.theme.LocalIsDarkTheme.current
                        ).first(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Map, contentDescription = null, tint = Color(0xFF38BDF8))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (showAllActiveStops) "All Active Dispatch Map" else "$selectedDay Dispatch Map",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (allActiveMarkers.size > displayedStops.size) {
                                                "${allActiveMarkers.size} Active Pool Markers • Tap any pin"
                                            } else {
                                                "${displayedStops.size} Pool Stops • Tap any pin"
                                            },
                                            color = Color(0xFFBAE6FD),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            if (useFallbackVectorMap) {
                                                fallbackFocusLatLng = null
                                                fullResetSignal += 1
                                            } else {
                                                fitCameraToStops(fullCameraState, fullMapWidthPx, fullMapHeightPx)
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = "Fit Bounds", tint = Color.White)
                                    }

                                    IconButton(
                                        onClick = { showFullscreenMap = false },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Close Fullscreen", tint = Color.White)
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                            ) {
                                Surface(
                                    onClick = nextMapType,
                                    shape = RoundedCornerShape(9.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(Icons.Default.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = mapModeSubtitle,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                if (hasOptimizationOpportunity && onOptimizeRoute != null && !showAllActiveStops) {
                                    Surface(
                                        onClick = onOptimizeRoute,
                                        shape = RoundedCornerShape(9.dp),
                                        color = Color(0xFFF5BD02),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .height(34.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp)
                                        ) {
                                            Icon(Icons.Default.AltRoute, contentDescription = null, tint = Color(0xFF0B2562), modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Optimize (-${routeOptimization.savingsDistanceMiles} mi)",
                                                color = Color(0xFF0B2562),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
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
                                allActiveMarkers = allActiveMarkers,
                                routeStopCoords = routeStopCoords,
                                optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity && !showAllActiveStops) optimizedStopCoords else emptyList(),
                                selectedStopId = selectedStop?.id,
                                focusedLatLng = fallbackFocusLatLng,
                                trackingState = trackingState,
                                liveOriginLatLng = if (etaOriginIsLiveGps) etaOriginLatLng else null,
                                stopEtasByCustomerId = stopEtasByCustomerId,
                                completedCustomerIds = completedCustomerIds,
                                mapType = mapType,
                                resetSignal = fullResetSignal,
                                allowDragPan = true,
                                viewportKey = "full|$selectedDay|$showAllActiveStops",
                                startLatLng = startLatLng,
                                startLabel = startLabel,
                                onStopSelected = { customer -> selectedStopIdState = customer.id },
                                onDismissSelection = { selectedStopIdState = null },
                                onResetView = {
                                    fallbackFocusLatLng = null
                                    fullResetSignal += 1
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            RouteGoogleMapContent(
                                cameraPositionState = fullCameraState,
                                mapType = mapType,
                                hasLocationPermission = hasLocationPermission,
                                allActiveMarkers = allActiveMarkers,
                                routeStopCoords = routeStopCoords,
                                optimizedStopCoords = if (showOptimizedPreview && hasOptimizationOpportunity && !showAllActiveStops) optimizedStopCoords else emptyList(),
                                selectedStopId = selectedStop?.id,
                                trackingState = trackingState,
                                stopEtasByCustomerId = stopEtasByCustomerId,
                                completedCustomerIds = completedCustomerIds,
                                startLatLng = startLatLng,
                                startLabel = startLabel,
                                startAddress = startAddress,
                                onMapLoaded = { fitCameraToStops(fullCameraState, fullMapWidthPx, fullMapHeightPx) },
                                onStopSelected = { customer ->
                                    selectedStopIdState = customer.id
                                }
                            )
                        }
                    }

                    // Selected Stop Bottom Sheet Bar
                    selectedStop?.let { stop ->
                        val stopNumber = stopNumberByCustomerId[stop.id]
                            ?: stop.stopOrder.takeIf { it > 0 }
                            ?: displayedStops.indexOfFirst { it.id == stop.id }.takeIf { it >= 0 }?.plus(1)
                            ?: 1
                        val stopServiceDay = resolveServiceDay(stop, selectedDay)
                        val stopEta = stopEtasByCustomerId[stop.id]
                        val isStopDone = stop.id in completedCustomerIds
                        val theme = getCustomerVisualTheme(
                            stop,
                            com.example.ui.theme.LocalIsDarkTheme.current,
                            com.example.ui.theme.LocalAppThemeMode.current
                        )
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
                                        text = "$stopServiceDay • Stop #$stopNumber · ${stop.name}",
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
                                    if (isStopDone) {
                                        Text(
                                            text = "Completed today",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF059669),
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else if (stopEta != null) {
                                        Text(
                                            text = "ETA ${stopEta.formattedEta} • ${stopEta.legDriveMinutes}m (${"%.1f".format(Locale.US, stopEta.legDistanceMiles)} mi) • ${trafficShortLabel(stopEta)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = trafficAccentColor(stopEta.trafficCondition),
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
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
                                    modifier = Modifier.height(48.dp)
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

private fun shortestWorldDx(targetWorldX: Double, centerWorldX: Double): Double {
    var dx = targetWorldX - centerWorldX
    if (dx > 0.5) dx -= 1.0
    if (dx < -0.5) dx += 1.0
    return dx
}

internal data class TilePixelBounds(
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int
)

internal fun computeTilePixelBounds(
    tileX: Int,
    tileY: Int,
    renderedTilePx: Double,
    topLeftWorldPxX: Double,
    topLeftWorldPxY: Double
): TilePixelBounds {
    val leftPx = floor((tileX * renderedTilePx) - topLeftWorldPxX).toInt()
    val rightPx = floor(((tileX + 1) * renderedTilePx) - topLeftWorldPxX).toInt()
    val topPx = floor((tileY * renderedTilePx) - topLeftWorldPxY).toInt()
    val bottomPx = floor(((tileY + 1) * renderedTilePx) - topLeftWorldPxY).toInt()
    return TilePixelBounds(
        leftPx = leftPx,
        topPx = topPx,
        widthPx = (rightPx - leftPx).coerceAtLeast(1) + 1,
        heightPx = (bottomPx - topPx).coerceAtLeast(1) + 1
    )
}

/**
 * Places a map tile at exact pixel coordinates and full un-clamped pixel dimensions even when a
 * fractional or magnified tile (e.g. Z10.7 or Z19.5 on a 360dp phone) is larger than the parent
 * map Box. Using Modifier.size() or Modifier.requiredSize() would clamp or center-shift oversized
 * tiles and tear gaps across the satellite imagery.
 */
internal fun Modifier.exactTileBounds(bounds: TilePixelBounds): Modifier = this.layout { measurable, _ ->
    val safeW = bounds.widthPx.coerceIn(1, 30_000)
    val safeH = bounds.heightPx.coerceIn(1, 30_000)
    val placeable = measurable.measure(Constraints.fixed(safeW, safeH))
    layout(0, 0) {
        placeable.place(x = bounds.leftPx, y = bounds.topPx)
    }
}

/**
 * Interactive Web-Mercator raster tile & geo-projected route map rendered when Google Maps SDK
 * tiles are unavailable (e.g. unconfigured MAPS_API_KEY or emulator Play Services tile block).
 * Supports smooth continuous zoom (3.0..19.5), pinch-to-zoom, 1-finger drag panning, double-tap
 * zoom, Fit-to-Route reset, CARTO Street / Esri Satellite / Hybrid road overlays with automatic
 * tile fallbacks, live GPS breadcrumb trail, and clickable numbered pool stop pins.
 */
@Composable
private fun InteractiveRouteFallbackCanvas(
    allActiveMarkers: List<ActiveCustomerMarker>,
    routeStopCoords: List<Pair<Customer, LatLng>>,
    optimizedStopCoords: List<Pair<Customer, LatLng>>,
    selectedStopId: String?,
    focusedLatLng: LatLng? = null,
    trackingState: RouteTrackingState,
    liveOriginLatLng: LatLng? = null,
    stopEtasByCustomerId: Map<String, StopEtaInfo> = emptyMap(),
    completedCustomerIds: Set<String> = emptySet(),
    mapType: MapType,
    resetSignal: Int,
    allowDragPan: Boolean,
    viewportKey: String = "default",
    startLatLng: LatLng = DEPOT_LAT_LNG,
    startLabel: String = "HQ Depot",
    onStopSelected: (Customer) -> Unit,
    onDismissSelection: () -> Unit = {},
    onResetView: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isSatelliteView = mapType == MapType.SATELLITE || mapType == MapType.HYBRID
    val isHybridView = mapType == MapType.HYBRID

    val anchorCoord = allActiveMarkers.firstOrNull()?.latLng ?: routeStopCoords.firstOrNull()?.second
    val showDepot = anchorCoord == null || (
        abs(anchorCoord.latitude - startLatLng.latitude) < 0.6 &&
            abs(anchorCoord.longitude - startLatLng.longitude) < 0.6
        )

    val allGeoPoints = remember(allActiveMarkers, routeStopCoords, trackingState.waypoints, showDepot, startLatLng) {
        buildList {
            if (showDepot) add(startLatLng)
            if (allActiveMarkers.isNotEmpty()) {
                allActiveMarkers.forEach { add(it.latLng) }
            } else {
                routeStopCoords.forEach { (_, latLng) -> add(latLng) }
            }
            if (trackingState.isTracking) {
                add(LatLng(trackingState.currentLat, trackingState.currentLng))
            }
            trackingState.waypoints.forEach { add(LatLng(it.latitude, it.longitude)) }
            if (isEmpty()) add(startLatLng)
        }
    }

    val minWorldX = remember(allGeoPoints) { allGeoPoints.minOf { lonToWorldX(it.longitude) } }
    val maxWorldX = remember(allGeoPoints) { allGeoPoints.maxOf { lonToWorldX(it.longitude) } }
    val minWorldY = remember(allGeoPoints) { allGeoPoints.minOf { latToWorldY(it.latitude) } }
    val maxWorldY = remember(allGeoPoints) { allGeoPoints.maxOf { latToWorldY(it.latitude) } }
    val fitCenterWorldX = ((minWorldX + maxWorldX) / 2.0).coerceIn(0.0, 1.0)
    val fitCenterWorldY = ((minWorldY + maxWorldY) / 2.0).coerceIn(0.05, 0.95)

    val stopIdsSignature = remember(allActiveMarkers, routeStopCoords) {
        if (allActiveMarkers.isNotEmpty()) {
            allActiveMarkers.joinToString(",") { it.customer.id }
        } else {
            routeStopCoords.joinToString(",") { it.first.id }
        }
    }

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

        val fitZoom = remember(minWorldX, maxWorldX, minWorldY, maxWorldY, widthPx, heightPx, allGeoPoints.size) {
            if (allGeoPoints.size <= 1) {
                14.0
            } else {
                val dx = (maxWorldX - minWorldX).coerceAtLeast(1e-6)
                val dy = (maxWorldY - minWorldY).coerceAtLeast(1e-6)
                val zoomForX = ln((widthPx * 0.72) / (tilePx * dx)) / ln(2.0)
                val zoomForY = ln((heightPx * 0.72) / (tilePx * dy)) / ln(2.0)
                minOf(zoomForX, zoomForY).coerceIn(3.0, 17.5)
            }
        }

        val cameraScopeKey = "$viewportKey|$stopIdsSignature|$resetSignal"
        var exactZoom by remember(cameraScopeKey) { mutableDoubleStateOf(fitZoom) }
        var viewCenterWorldX by remember(cameraScopeKey) { mutableDoubleStateOf(fitCenterWorldX) }
        var viewCenterWorldY by remember(cameraScopeKey) { mutableDoubleStateOf(fitCenterWorldY) }
        var didSetInitialFit by remember(cameraScopeKey) { mutableStateOf(false) }

        LaunchedEffect(cameraScopeKey, fitZoom, widthPx, heightPx) {
            if (!didSetInitialFit && widthPx > 2f && heightPx > 2f) {
                exactZoom = fitZoom
                viewCenterWorldX = fitCenterWorldX
                viewCenterWorldY = fitCenterWorldY
                didSetInitialFit = true
            }
        }

        LaunchedEffect(focusedLatLng) {
            if (focusedLatLng != null) {
                viewCenterWorldX = lonToWorldX(focusedLatLng.longitude).coerceIn(0.0, 1.0)
                viewCenterWorldY = latToWorldY(focusedLatLng.latitude).coerceIn(0.05, 0.95)
                if (exactZoom < 15.0) {
                    exactZoom = 15.0
                }
            }
        }

        val clampedZoom = exactZoom.coerceIn(3.0, 19.5)
        val maxNativeTileZoom = if (isSatelliteView) 17 else 18
        val tileZoom = floor(clampedZoom).toInt().coerceIn(2, maxNativeTileZoom)
        val tileScale = 2.0.pow(clampedZoom - tileZoom)
        val numTiles = 1 shl tileZoom
        val renderedTilePx = tilePx * tileScale
        val worldPx = renderedTilePx * numTiles
        val centerWorldX = ((viewCenterWorldX % 1.0) + 1.0) % 1.0
        val centerWorldY = viewCenterWorldY.coerceIn(0.05, 0.95)
        val topLeftWorldPxX = (centerWorldX * worldPx) - (widthPx / 2.0)
        val topLeftWorldPxY = (centerWorldY * worldPx) - (heightPx / 2.0)

        fun project(latLng: LatLng): Offset {
            val wx = lonToWorldX(latLng.longitude)
            val wy = latToWorldY(latLng.latitude)
            val dx = shortestWorldDx(wx, centerWorldX)
            return Offset(
                x = ((widthPx / 2.0) + (dx * worldPx)).toFloat(),
                y = ((wy * worldPx) - topLeftWorldPxY).toFloat()
            )
        }

        val minTileX = floor(topLeftWorldPxX / renderedTilePx).toInt()
        val maxTileX = floor((topLeftWorldPxX + widthPx) / renderedTilePx).toInt()
        val minTileY = floor(topLeftWorldPxY / renderedTilePx).toInt().coerceIn(0, numTiles - 1)
        val maxTileY = floor((topLeftWorldPxY + heightPx) / renderedTilePx).toInt().coerceIn(0, numTiles - 1)
        val midTileX = (minTileX + maxTileX) / 2.0
        val midTileY = (minTileY + maxTileY) / 2.0

        val visibleTiles = remember(tileZoom, minTileX, maxTileX, minTileY, maxTileY) {
            buildList {
                for (ty in minTileY..maxTileY) {
                    for (tx in minTileX..maxTileX) {
                        val wrappedX = ((tx % numTiles) + numTiles) % numTiles
                        add(Triple(tx, ty, wrappedX))
                    }
                }
            }
                .sortedBy { (tx, ty, _) ->
                    val dx = tx - midTileX
                    val dy = ty - midTileY
                    dx * dx + dy * dy
                }
                .take(72)
        }

        val parentTileZoom = (tileZoom - 1).coerceAtLeast(2)
        val parentNumTiles = 1 shl parentTileZoom
        val parentRenderedTilePx = tilePx * 2.0.pow(clampedZoom - parentTileZoom)
        val minParentX = floor(topLeftWorldPxX / parentRenderedTilePx).toInt()
        val maxParentX = floor((topLeftWorldPxX + widthPx) / parentRenderedTilePx).toInt()
        val minParentY = floor(topLeftWorldPxY / parentRenderedTilePx).toInt().coerceIn(0, parentNumTiles - 1)
        val maxParentY = floor((topLeftWorldPxY + heightPx) / parentRenderedTilePx).toInt().coerceIn(0, parentNumTiles - 1)
        val visibleParentTiles = remember(parentTileZoom, minParentX, maxParentX, minParentY, maxParentY) {
            buildList {
                for (py in minParentY..maxParentY) {
                    for (px in minParentX..maxParentX) {
                        val wrappedX = ((px % parentNumTiles) + parentNumTiles) % parentNumTiles
                        add(Triple(px, py, wrappedX))
                    }
                }
            }.take(24)
        }

        // 1. Offline styled geo-plot canvas beneath live raster tiles
        val projectedMarkers = remember(allActiveMarkers, clampedZoom, centerWorldX, centerWorldY, widthPx, heightPx) {
            allActiveMarkers.map { marker -> marker to project(marker.latLng) }
        }
        val projectedRouteStops = remember(routeStopCoords, clampedZoom, centerWorldX, centerWorldY, widthPx, heightPx) {
            routeStopCoords.map { (_, latLng) -> project(latLng) }
        }
        val projectedOptimizedStops = remember(optimizedStopCoords, clampedZoom, centerWorldX, centerWorldY, widthPx, heightPx) {
            optimizedStopCoords.map { (_, latLng) -> project(latLng) }
        }
        val projectedDepot = if (showDepot) project(startLatLng) else null

        val interactionModifier = if (allowDragPan) {
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx, tilePx) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val oldZoom = exactZoom.coerceIn(3.0, 19.5)
                        val oldWorldPx = tilePx * 2.0.pow(oldZoom)
                        val zoomDeltaFromPinch = if (gestureZoom > 0f) ln(gestureZoom.toDouble()) / ln(2.0) else 0.0
                        val newZoom = (oldZoom + zoomDeltaFromPinch).coerceIn(3.0, 19.5)
                        val newWorldPx = tilePx * 2.0.pow(newZoom)

                        val prevCentroidOffsetX = (centroid.x - pan.x) - (widthPx / 2.0)
                        val prevCentroidOffsetY = (centroid.y - pan.y) - (heightPx / 2.0)
                        val anchorWorldX = viewCenterWorldX + (prevCentroidOffsetX / oldWorldPx)
                        val anchorWorldY = viewCenterWorldY + (prevCentroidOffsetY / oldWorldPx)

                        val curCentroidOffsetX = centroid.x - (widthPx / 2.0)
                        val curCentroidOffsetY = centroid.y - (heightPx / 2.0)
                        val nextCenterX = anchorWorldX - (curCentroidOffsetX / newWorldPx)
                        val nextCenterY = anchorWorldY - (curCentroidOffsetY / newWorldPx)

                        exactZoom = newZoom
                        viewCenterWorldX = ((nextCenterX % 1.0) + 1.0) % 1.0
                        viewCenterWorldY = nextCenterY.coerceIn(0.05, 0.95)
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

            // 2. Parent-zoom underlay prevents blank flicker or broken Satellite tiles during rapid pinch-zoom
            if (parentTileZoom < tileZoom) {
                visibleParentTiles.forEach { (px, py, wrappedPx) ->
                    key(parentTileZoom, px, py, isSatelliteView) {
                        val parentBounds = computeTilePixelBounds(
                            tileX = px,
                            tileY = py,
                            renderedTilePx = parentRenderedTilePx,
                            topLeftWorldPxX = topLeftWorldPxX,
                            topLeftWorldPxY = topLeftWorldPxY
                        )
                        val parentUrl = if (isSatelliteView) {
                            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$parentTileZoom/$py/$wrappedPx"
                        } else {
                            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$parentTileZoom/$py/$wrappedPx"
                        }
                        val parentReq = remember(parentUrl) {
                            ImageRequest.Builder(context)
                                .data(parentUrl)
                                .size(CoilSize.ORIGINAL)
                                .addHeader("User-Agent", "RainbowPoolsAndroid/${BuildConfig.VERSION_NAME}")
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .allowRgb565(true)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = parentReq,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.exactTileBounds(parentBounds)
                        )
                    }
                }
            }

            // 3. Live Web-Mercator Satellite / Hybrid / Street raster tiles (Satellite stays Satellite on error)
            visibleTiles.forEach { (tx, ty, wrappedX) ->
                key(tileZoom, tx, ty, mapType) {
                    val tileBounds = computeTilePixelBounds(
                        tileX = tx,
                        tileY = ty,
                        renderedTilePx = renderedTilePx,
                        topLeftWorldPxX = topLeftWorldPxX,
                        topLeftWorldPxY = topLeftWorldPxY
                    )
                    val primaryTileUrl = if (isSatelliteView) {
                        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$tileZoom/$ty/$wrappedX"
                    } else {
                        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$tileZoom/$ty/$wrappedX"
                    }
                    val fallbackTileUrl = if (isSatelliteView) {
                        null
                    } else {
                        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$tileZoom/$ty/$wrappedX"
                    }
                    val osmFallbackTileUrl = if (isSatelliteView) {
                        null
                    } else {
                        "https://tile.openstreetmap.org/$tileZoom/$wrappedX/$ty.png"
                    }

                    var fallbackTier by remember(primaryTileUrl) { mutableIntStateOf(0) }
                    val activeUrl = when {
                        fallbackTier == 0 -> primaryTileUrl
                        fallbackTier == 1 && fallbackTileUrl != null -> fallbackTileUrl
                        osmFallbackTileUrl != null -> osmFallbackTileUrl
                        else -> primaryTileUrl
                    }
                    val baseRequest = remember(activeUrl) {
                        ImageRequest.Builder(context)
                            .data(activeUrl)
                            .size(CoilSize.ORIGINAL)
                            .addHeader("User-Agent", "RainbowPoolsAndroid/${BuildConfig.VERSION_NAME}")
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .allowRgb565(true)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = baseRequest,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        onError = {
                            if (!isSatelliteView && fallbackTier < 2) {
                                fallbackTier += 1
                            }
                        },
                        modifier = Modifier
                            .exactTileBounds(tileBounds)
                            .testTag("map_raster_tile_${tileZoom}_${tx}_${ty}")
                    )

                    if (isHybridView) {
                        val roadsUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$tileZoom/$ty/$wrappedX"
                        val roadsRequest = remember(roadsUrl) {
                            ImageRequest.Builder(context)
                                .data(roadsUrl)
                                .size(CoilSize.ORIGINAL)
                                .addHeader("User-Agent", "RainbowPoolsAndroid/${BuildConfig.VERSION_NAME}")
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = roadsRequest,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.exactTileBounds(tileBounds)
                        )

                        val labelsUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$tileZoom/$ty/$wrappedX"
                        val labelsRequest = remember(labelsUrl) {
                            ImageRequest.Builder(context)
                                .data(labelsUrl)
                                .size(CoilSize.ORIGINAL)
                                .addHeader("User-Agent", "RainbowPoolsAndroid/${BuildConfig.VERSION_NAME}")
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = labelsRequest,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.exactTileBounds(tileBounds)
                        )
                    }
                }
            }

            // 3. Vector Route Polylines + Pin Tap / Double-Tap Zoom Handling
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(projectedMarkers, widthPx, heightPx, tilePx) {
                        detectTapGestures(
                            onDoubleTap = { tap ->
                                val oldZoom = exactZoom.coerceIn(3.0, 19.5)
                                val oldWorldPx = tilePx * 2.0.pow(oldZoom)
                                val newZoom = (oldZoom + 1.25).coerceIn(3.0, 19.5)
                                val newWorldPx = tilePx * 2.0.pow(newZoom)
                                val dxPx = tap.x - (widthPx / 2.0)
                                val dyPx = tap.y - (heightPx / 2.0)
                                val tappedWorldX = viewCenterWorldX + (dxPx / oldWorldPx)
                                val tappedWorldY = viewCenterWorldY + (dyPx / oldWorldPx)
                                exactZoom = newZoom
                                viewCenterWorldX = (((tappedWorldX - (dxPx / newWorldPx)) % 1.0) + 1.0) % 1.0
                                viewCenterWorldY = (tappedWorldY - (dyPx / newWorldPx)).coerceIn(0.05, 0.95)
                            },
                            onTap = { tap ->
                                val hit = projectedMarkers.minByOrNull { (_, pos) ->
                                    hypot((tap.x - pos.x).toDouble(), (tap.y - pos.y).toDouble())
                                }
                                if (hit != null) {
                                    val dist = hypot((tap.x - hit.second.x).toDouble(), (tap.y - hit.second.y).toDouble())
                                    if (dist <= 44.dp.toPx()) {
                                        onStopSelected(hit.first.customer)
                                    }
                                }
                            }
                        )
                    }
            ) {
                val polyOffsets = buildList {
                    if (projectedDepot != null && projectedRouteStops.isNotEmpty()) add(projectedDepot)
                    addAll(projectedRouteStops)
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
        if (projectedDepot != null &&
            projectedDepot.x in -64f..(widthPx + 64f) &&
            projectedDepot.y in -64f..(heightPx + 64f)
        ) {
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
                        contentDescription = startLabel,
                        tint = Color(0xFFF5BD02),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Live Technician Truck Pin (or Current GPS Dot when GPS is active without route tracking)
        if (trackingState.isTracking) {
            val truckOffset = project(LatLng(trackingState.currentLat, trackingState.currentLng))
            if (truckOffset.x in -64f..(widthPx + 64f) && truckOffset.y in -64f..(heightPx + 64f)) {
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
        } else if (liveOriginLatLng != null) {
            val gpsOffset = project(liveOriginLatLng)
            if (gpsOffset.x in -48f..(widthPx + 48f) && gpsOffset.y in -48f..(heightPx + 48f)) {
                val halfPx = with(density) { 10.dp.toPx() }
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0284C7),
                    border = BorderStroke(2.5.dp, Color.White),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (gpsOffset.x - halfPx).roundToInt(),
                                (gpsOffset.y - halfPx).roundToInt()
                            )
                        }
                        .size(20.dp)
                        .testTag("fallback_live_gps_dot")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }
        }

        // Dynamic Active Customer Coordinate Markers (selected-day stops + live ETA pills + all other active pools)
        projectedMarkers.forEach { (marker, pos) ->
            if (pos.x in -64f..(widthPx + 64f) && pos.y in -64f..(heightPx + 64f)) {
                val customer = marker.customer
                val isSelected = customer.id == selectedStopId
                val isCompleted = customer.id in completedCustomerIds
                val stopEta = stopEtasByCustomerId[customer.id]
                val theme = getCustomerVisualTheme(
                    customer,
                    com.example.ui.theme.LocalIsDarkTheme.current,
                    com.example.ui.theme.LocalAppThemeMode.current
                )
                val dayColor = dayAccentColor(marker.serviceDay)
                val pinBg = when {
                    isSelected -> Color(0xFF0B2562)
                    isCompleted -> Color(0xFF059669)
                    marker.isSelectedDayStop -> theme.primaryColor
                    else -> dayColor
                }
                val pinSize = when {
                    isSelected -> 36.dp
                    marker.isSelectedDayStop -> 30.dp
                    else -> 26.dp
                }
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
                            .background(pinBg)
                            .border(
                                width = if (isSelected) 2.5.dp else 2.dp,
                                color = if (isSelected) Color(0xFFF5BD02) else Color.White,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isCompleted) "✓" else "${marker.stopNumber}",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = if (isSelected) 14.sp else if (marker.isSelectedDayStop) 12.sp else 11.sp
                        )
                    }
                    if (!marker.isSelectedDayStop) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xDD0B2562),
                            border = BorderStroke(0.75.dp, dayColor.copy(alpha = 0.85f)),
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            Text(
                                text = marker.serviceDay.take(3),
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                            )
                        }
                    } else if (stopEta != null && !isCompleted) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xE60B1F4D),
                            border = BorderStroke(
                                0.9.dp,
                                trafficAccentColor(stopEta.trafficCondition).copy(alpha = 0.9f)
                            ),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("fallback_pin_eta_${customer.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(trafficAccentColor(stopEta.trafficCondition))
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stopEta.formattedEta,
                                    color = Color.White,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Anchored Marker Popup displaying Service Day, Stop Number & Traffic ETA (theme-aware)
        val isPopupDark = com.example.ui.theme.LocalIsDarkTheme.current
        val selectedProjectedMarker = projectedMarkers.find { it.first.customer.id == selectedStopId }
        if (selectedProjectedMarker != null) {
            val (selMarker, selPos) = selectedProjectedMarker
            if (selPos.x in -48f..(widthPx + 48f) && selPos.y in -48f..(heightPx + 48f)) {
                val selStopEta = stopEtasByCustomerId[selMarker.customer.id]
                val selCompleted = selMarker.customer.id in completedCustomerIds
                val popupWidthDp = 236.dp
                val popupWidthPx = with(density) { popupWidthDp.toPx() }
                val popupEstHeightPx = with(density) { 108.dp.toPx() }
                val marginPx = with(density) { 10.dp.toPx() }
                val topClearancePx = with(density) { 46.dp.toPx() }
                val rawLeft = selPos.x - (popupWidthPx / 2f)
                val clampedLeft = rawLeft.coerceIn(marginPx, (widthPx - popupWidthPx - marginPx).coerceAtLeast(marginPx))
                val preferredTop = selPos.y - popupEstHeightPx - with(density) { 24.dp.toPx() }
                val clampedTop = if (preferredTop >= topClearancePx) {
                    preferredTop
                } else {
                    (selPos.y + with(density) { 24.dp.toPx() }).coerceAtMost((heightPx - popupEstHeightPx - marginPx).coerceAtLeast(topClearancePx))
                }
                val accent = dayAccentColor(selMarker.serviceDay)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.75f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .offset { IntOffset(clampedLeft.roundToInt(), clampedTop.roundToInt()) }
                        .width(popupWidthDp)
                        .testTag("map_marker_popup_${selMarker.customer.id}")
                ) {
                    Column(modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = if (isPopupDark) 0.24f else 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "${selMarker.serviceDay} • Stop #${selMarker.stopNumber}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isPopupDark) Color.White else accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismissSelection,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .testTag("map_marker_popup_dismiss")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss popup",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "#${selMarker.stopNumber} ${selMarker.customer.name}",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        if (selMarker.customer.address.isNotBlank()) {
                            Text(
                                text = selMarker.customer.address,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                        if (selCompleted) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "✓ Completed today",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = if (isPopupDark) Color(0xFF4ADE80) else Color(0xFF059669),
                                fontWeight = FontWeight.Bold
                            )
                        } else if (selStopEta != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = trafficAccentColor(selStopEta.trafficCondition),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "ETA ${selStopEta.formattedEta} • ${selStopEta.legDriveMinutes}m",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = trafficAccentColor(selStopEta.trafficCondition).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = trafficShortLabel(selStopEta),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = trafficAccentColor(selStopEta.trafficCondition),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top-left Mode & Zoom Level Badges (padded to never collide with zoom stack)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 10.dp, end = 66.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSatelliteView) Color(0xCC0B1F4D) else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(
                    1.dp,
                    if (isSatelliteView) Color(0x557DD3FC) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = if (isSatelliteView) "SATELLITE ROUTE PLOT" else "STREET ROUTE PLOT",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSatelliteView) Color(0xFF7DD3FC) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC0B1F4D),
                border = BorderStroke(1.dp, Color(0x447DD3FC))
            ) {
                Text(
                    text = "Z${"%.1f".format(Locale.US, clampedZoom)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .testTag("map_zoom_level_badge")
                )
            }
        }

        // Unified Glass Zoom Control Stack (top-right, 48dp accessible touch targets)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { exactZoom = (exactZoom + 1.0).coerceIn(3.0, 19.5) },
                    enabled = clampedZoom < 19.4,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_in_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Zoom In",
                        tint = if (clampedZoom < 19.4) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    modifier = Modifier.width(32.dp)
                )
                IconButton(
                    onClick = { exactZoom = (exactZoom - 1.0).coerceIn(3.0, 19.5) },
                    enabled = clampedZoom > 3.1,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_out_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Zoom Out",
                        tint = if (clampedZoom > 3.1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    modifier = Modifier.width(32.dp)
                )
                IconButton(
                    onClick = {
                        exactZoom = fitZoom
                        viewCenterWorldX = fitCenterWorldX
                        viewCenterWorldY = fitCenterWorldY
                        onResetView?.invoke()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_fit_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomOutMap,
                        contentDescription = "Fit Route",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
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
                text = if (isSatelliteView) "© Esri" else "© CARTO • OSM",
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
    allActiveMarkers: List<ActiveCustomerMarker>,
    routeStopCoords: List<Pair<Customer, LatLng>>,
    optimizedStopCoords: List<Pair<Customer, LatLng>>,
    selectedStopId: String?,
    trackingState: RouteTrackingState,
    stopEtasByCustomerId: Map<String, StopEtaInfo> = emptyMap(),
    completedCustomerIds: Set<String> = emptySet(),
    startLatLng: LatLng = DEPOT_LAT_LNG,
    startLabel: String = "HQ Depot",
    startAddress: String = "5350 Bogdonoff Dr, Seffner, FL",
    onMapLoaded: () -> Unit,
    onStopSelected: (Customer) -> Unit
) {
    val routePolylinePoints = remember(routeStopCoords, startLatLng) {
        buildList {
            val first = routeStopCoords.firstOrNull()?.second
            if (first != null &&
                abs(first.latitude - startLatLng.latitude) < 0.6 &&
                abs(first.longitude - startLatLng.longitude) < 0.6
            ) {
                add(startLatLng)
            }
            routeStopCoords.forEach { (_, latLng) -> add(latLng) }
        }
    }
    val optimizedPolylinePoints = remember(optimizedStopCoords, startLatLng) {
        buildList {
            val first = optimizedStopCoords.firstOrNull()?.second
            if (first != null &&
                abs(first.latitude - startLatLng.latitude) < 0.6 &&
                abs(first.longitude - startLatLng.longitude) < 0.6
            ) {
                add(startLatLng)
            }
            optimizedStopCoords.forEach { (_, latLng) -> add(latLng) }
        }
    }

    val isSatelliteOrHybrid = mapType == MapType.SATELLITE || mapType == MapType.HYBRID
    LaunchedEffect(isSatelliteOrHybrid) {
        if (isSatelliteOrHybrid && cameraPositionState.position.tilt != 0f) {
            cameraPositionState.position = CameraPosition.Builder(cameraPositionState.position)
                .tilt(0f)
                .build()
        }
    }
    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = mapType,
            isMyLocationEnabled = hasLocationPermission,
            isTrafficEnabled = true,
            isBuildingEnabled = !isSatelliteOrHybrid
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = true,
            zoomGesturesEnabled = true,
            scrollGesturesEnabled = true,
            tiltGesturesEnabled = !isSatelliteOrHybrid,
            rotationGesturesEnabled = true,
            compassEnabled = true,
            myLocationButtonEnabled = hasLocationPermission,
            mapToolbarEnabled = false
        ),
        onMapLoaded = onMapLoaded
    ) {
        // 1. Starting Point (Technician Home or HQ Depot) Marker
        val anchorCoord = allActiveMarkers.firstOrNull()?.latLng ?: routeStopCoords.firstOrNull()?.second
        val showDepot = anchorCoord == null || (
            abs(anchorCoord.latitude - startLatLng.latitude) < 0.6 &&
                abs(anchorCoord.longitude - startLatLng.longitude) < 0.6
            )
        if (showDepot) {
            val depotState = remember(startLatLng) { MarkerState(position = startLatLng) }
            MarkerComposable(
                state = depotState,
                title = startLabel,
                snippet = startAddress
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

        // 5. Dynamic Coordinate Markers for All Active Customers (with Service Day, Stop Number & Traffic ETA)
        allActiveMarkers.forEach { marker ->
            val customer = marker.customer
            val latLng = marker.latLng
            val isSelected = customer.id == selectedStopId
            val isCompleted = customer.id in completedCustomerIds
            val stopEta = stopEtasByCustomerId[customer.id]
            val theme = getCustomerVisualTheme(
                customer,
                com.example.ui.theme.LocalIsDarkTheme.current,
                com.example.ui.theme.LocalAppThemeMode.current
            )
            val dayColor = dayAccentColor(marker.serviceDay)
            val pinBg = when {
                isSelected -> Color(0xFF0B2562)
                isCompleted -> Color(0xFF059669)
                marker.isSelectedDayStop -> theme.primaryColor
                else -> dayColor
            }
            val markerState = remember(customer.id, latLng.latitude, latLng.longitude) {
                MarkerState(position = latLng)
            }
            val markerSnippet = when {
                isCompleted -> "Completed • ${marker.serviceDay} • ${customer.address}"
                stopEta != null -> "ETA ${stopEta.formattedEta} • ${stopEta.legDriveMinutes}m drive (${trafficShortLabel(stopEta)}) • ${customer.address}"
                else -> "${marker.serviceDay} • Stop #${marker.stopNumber} • ${customer.address}"
            }

            MarkerComposable(
                keys = arrayOf<Any>(
                    customer.id,
                    marker.serviceDay,
                    marker.stopNumber,
                    marker.isSelectedDayStop,
                    isSelected,
                    isCompleted,
                    stopEta?.formattedEta ?: "",
                    stopEta?.trafficCondition?.name ?: "",
                    latLng.latitude,
                    latLng.longitude
                ),
                state = markerState,
                zIndex = if (isSelected) 3f else if (marker.isSelectedDayStop) 2f else 1f,
                title = "${customer.name} • Stop #${marker.stopNumber}",
                snippet = markerSnippet,
                onClick = {
                    onStopSelected(customer)
                    false
                }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 38.dp else if (marker.isSelectedDayStop) 32.dp else 28.dp)
                            .shadow(if (isSelected) 6.dp else 3.dp, CircleShape)
                            .clip(CircleShape)
                            .background(pinBg)
                            .border(
                                width = if (isSelected) 3.dp else 2.dp,
                                color = if (isSelected) Color(0xFFF5BD02) else Color.White,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isCompleted) "✓" else "${marker.stopNumber}",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = if (isSelected) 15.sp else if (marker.isSelectedDayStop) 13.sp else 11.sp
                        )
                    }
                    if (!marker.isSelectedDayStop) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xDD0B2562),
                            border = BorderStroke(0.75.dp, dayColor.copy(alpha = 0.85f)),
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            Text(
                                text = marker.serviceDay.take(3),
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                            )
                        }
                    } else if (stopEta != null && !isCompleted) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xE60B1F4D),
                            border = BorderStroke(
                                1.dp,
                                trafficAccentColor(stopEta.trafficCondition).copy(alpha = 0.9f)
                            ),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(trafficAccentColor(stopEta.trafficCondition))
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stopEta.formattedEta,
                                    color = Color.White,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        // Pin pointer tail
                        Box(
                            modifier = Modifier
                                .size(width = 8.dp, height = 5.dp)
                                .background(
                                    if (isSelected) Color(0xFFF5BD02) else pinBg,
                                    RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                                )
                        )
                    }
                }
            }
        }
    }
}

private fun resolveSafeLatLng(customer: Customer, index: Int): LatLng {
    val lat = customer.latitude
    val lon = customer.longitude
    val isValid = lat.isFinite() && lon.isFinite() &&
        !(lat == 0.0 && lon == 0.0) &&
        lat in -85.0..85.0 && lon in -180.0..180.0
    return if (!isValid) {
        LatLng(
            DEPOT_LAT_LNG.latitude + (index * 0.012 - 0.018),
            DEPOT_LAT_LNG.longitude + ((index % 3) * 0.014 - 0.014)
        )
    } else {
        LatLng(lat, lon)
    }
}

@Composable
private fun SelectedStopDetailDrawer(
    stop: Customer,
    stopZeroIdx: Int,
    stopIdx: Int,
    serviceDay: String,
    isOnSelectedDay: Boolean,
    legMiles: Double,
    legMinutes: Int,
    stopEta: StopEtaInfo?,
    isCompleted: Boolean,
    originLabel: String,
    optimizedRank: Int?,
    showSchedulingControls: Boolean,
    totalDisplayedStops: Int,
    isOverlayCard: Boolean,
    onDismiss: () -> Unit,
    onSelectCustomerProfile: () -> Unit,
    onStartService: () -> Unit,
    onMoveStopUp: (() -> Unit)?,
    onMoveStopDown: (() -> Unit)?,
    onReassignDay: (() -> Unit)?
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val theme = getCustomerVisualTheme(stop, isDark, themeMode)
    val dayColor = dayAccentColor(serviceDay)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = if (isOverlayCard) RoundedCornerShape(16.dp) else RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 2.dp,
            color = theme.borderColor.copy(alpha = if (isDark) 0.88f else 0.90f)
        ),
        shadowElevation = if (isOverlayCard) 10.dp else 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.background(
                Brush.verticalGradient(listOf(theme.cardTint, MaterialTheme.colorScheme.surface))
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .background(theme.gradient)
            )
            Column(modifier = Modifier.padding(11.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectCustomerProfile() }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isCompleted) Color(0xFF059669) else if (isOnSelectedDay) theme.primaryColor else dayColor)
                                .border(1.5.dp, theme.accentStripe, RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCompleted) "✓" else "$stopIdx",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stop.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Service Day: $serviceDay • Stop #$stopIdx • ${stop.poolType}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = dayColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stop.address,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isCompleted) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Completed today",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = Color(0xFF059669),
                                    fontWeight = FontWeight.Bold
                                )
                            } else if (stopEta != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                val tColor = trafficAccentColor(stopEta.trafficCondition)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.testTag("stop_eta_badge_${stop.id}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, tColor.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = "Estimated arrival time",
                                                tint = tColor,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "ETA ${stopEta.formattedEta}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = tColor
                                            )
                                        }
                                    }
                                    val fromPrefix = if (stopZeroIdx == 0) "from $originLabel" else "leg"
                                    val optSuffix = if (optimizedRank != null) " • Opt #$optimizedRank" else ""
                                    Text(
                                        text = "${stopEta.legDriveMinutes}m (${"%.1f".format(Locale.US, stopEta.legDistanceMiles)} mi $fromPrefix) • ${trafficShortLabel(stopEta)}$optSuffix",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else if (isOnSelectedDay) {
                                val legPrefix = if (stopZeroIdx == 0) "From $originLabel" else "From #$stopZeroIdx"
                                val optSuffix = if (optimizedRank != null) " • Opt #$optimizedRank" else ""
                                Text(
                                    text = "$legPrefix: ${"%.1f".format(Locale.US, legMiles)} mi (~$legMinutes min)$optSuffix",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = Color(0xFF0284C7),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close stop details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            val coord = resolveSafeLatLng(stop, stopIdx - 1)
                            val navDest = stop.address.trim().ifBlank { "${coord.latitude},${coord.longitude}" }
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
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Navigate", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = onStartService,
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Service Pool", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (showSchedulingControls) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onMoveStopUp != null) {
                            Surface(
                                onClick = onMoveStopUp,
                                enabled = stopZeroIdx > 0,
                                shape = RoundedCornerShape(10.dp),
                                color = if (stopZeroIdx > 0) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(44.dp)
                                    .testTag("map_move_stop_up")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Move stop earlier",
                                        tint = if (stopZeroIdx > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Earlier",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (stopZeroIdx > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onMoveStopDown != null) {
                            val canMoveDown = stopZeroIdx < totalDisplayedStops - 1
                            Surface(
                                onClick = onMoveStopDown,
                                enabled = canMoveDown,
                                shape = RoundedCornerShape(10.dp),
                                color = if (canMoveDown) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(44.dp)
                                    .testTag("map_move_stop_down")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Move stop later",
                                        tint = if (canMoveDown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Later",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (canMoveDown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onReassignDay != null) {
                            Surface(
                                onClick = onReassignDay,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .minimumInteractiveComponentSize()
                                    .height(44.dp)
                                    .testTag("map_reassign_day")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = "Reassign Day or Tech",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Reassign",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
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
