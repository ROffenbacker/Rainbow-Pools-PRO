package com.example.ui.components

import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size as CoilSize
import com.example.BuildConfig
import com.example.data.model.Customer
import com.example.util.LiveWeatherSnapshot
import com.example.util.WeatherAlertItem
import com.example.util.WeatherAlertSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MajorWeatherAlertBanner(
    alerts: List<WeatherAlertItem>,
    onOpenRadar: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val leadAlert = alerts.firstOrNull() ?: return
    val isExtremeOrSevere = leadAlert.severity == WeatherAlertSeverity.EXTREME ||
        leadAlert.severity == WeatherAlertSeverity.SEVERE

    val bannerBg = if (isExtremeOrSevere) {
        Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFB91C1C), Color(0xFF7F1D1D)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF92400E), Color(0xFFB45309), Color(0xFF78350F)))
    }
    val borderColor = if (isExtremeOrSevere) Color(0xFFFCA5A5) else Color(0xFFFDE68A)

    Surface(
        onClick = onOpenRadar,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("major_weather_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(bannerBg)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Major Live Weather Alert",
                    tint = Color(0xFFFEF08A),
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = if (alerts.size > 1) "${leadAlert.severity.label} • ${alerts.size} ALERTS" else leadAlert.severity.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (leadAlert.expiresDisplay.isNotBlank()) {
                        Text(
                            text = "Until ${leadAlert.expiresDisplay}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = Color(0xFFFEF3C7),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = leadAlert.event,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tap for live weather radar & technician safety guidance",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("dismiss_weather_alert_banner_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss weather alert banner",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

enum class RadarBaseLayer(val key: String, val label: String) {
    STANDARD("standard", "Standard"),
    SATELLITE("satellite", "Satellite"),
    TERRAIN("terrain", "Terrain");

    fun next(): RadarBaseLayer = when (this) {
        STANDARD -> SATELLITE
        SATELLITE -> TERRAIN
        TERRAIN -> STANDARD
    }
}

private data class RadarFrameSpec(
    val layer: String,
    val offsetMin: Int
)

private val NOAA_NEXRAD_FRAMES = listOf(
    RadarFrameSpec("nexrad-n0q-900913-m50m", 50),
    RadarFrameSpec("nexrad-n0q-900913-m45m", 45),
    RadarFrameSpec("nexrad-n0q-900913-m40m", 40),
    RadarFrameSpec("nexrad-n0q-900913-m35m", 35),
    RadarFrameSpec("nexrad-n0q-900913-m30m", 30),
    RadarFrameSpec("nexrad-n0q-900913-m25m", 25),
    RadarFrameSpec("nexrad-n0q-900913-m20m", 20),
    RadarFrameSpec("nexrad-n0q-900913-m15m", 15),
    RadarFrameSpec("nexrad-n0q-900913-m10m", 10),
    RadarFrameSpec("nexrad-n0q-900913-m05m", 5),
    RadarFrameSpec("nexrad-n0q-900913", 0)
)

@Stable
private class RadarTileBitmapStore(maxEntries: Int = 280) {
    private val lock = Any()
    private val bitmaps = LruCache<String, ImageBitmap>(maxEntries)
    private val inFlight = HashSet<String>()
    private val failed = HashSet<String>()

    var version by mutableIntStateOf(0)
        private set

    fun get(url: String): ImageBitmap? = synchronized(lock) { bitmaps.get(url) }

    fun hasFailed(url: String): Boolean = synchronized(lock) { failed.contains(url) }

    fun tryStartFetch(url: String): Boolean = synchronized(lock) {
        if (bitmaps.get(url) != null || inFlight.contains(url) || failed.contains(url)) {
            false
        } else {
            inFlight.add(url)
            true
        }
    }

    fun finishSuccess(url: String, bitmap: ImageBitmap) {
        synchronized(lock) {
            inFlight.remove(url)
            failed.remove(url)
            bitmaps.put(url, bitmap)
        }
        version += 1
    }

    fun finishFailure(url: String) {
        synchronized(lock) {
            inFlight.remove(url)
            failed.add(url)
        }
        version += 1
    }

    fun cancelInFlight(url: String) {
        synchronized(lock) {
            inFlight.remove(url)
        }
    }

    fun clearFailures() {
        synchronized(lock) {
            failed.clear()
        }
    }
}

@Stable
private class RadarViewportState(
    initialWorldX: Double,
    initialWorldY: Double
) {
    var anchorWorldX: Double = initialWorldX
    var anchorWorldY: Double = initialWorldY
    var viewCenterWorldX by mutableDoubleStateOf(initialWorldX)
    var viewCenterWorldY by mutableDoubleStateOf(initialWorldY)
    var exactZoom by mutableDoubleStateOf(8.0)
    var isPlaying by mutableStateOf(true)
    var isInteracting by mutableStateOf(false)
    var frameIndex by mutableIntStateOf(NOAA_NEXRAD_FRAMES.lastIndex)
    var previousFrameIndex by mutableIntStateOf(NOAA_NEXRAD_FRAMES.lastIndex)
    var radarOpacity by mutableFloatStateOf(0.76f)
    var showWeatherHud by mutableStateOf(true)
    val tileStore = RadarTileBitmapStore(maxEntries = 300)

    fun updateAnchor(worldX: Double, worldY: Double) {
        val wasAtPreviousAnchor = abs(viewCenterWorldX - anchorWorldX) < 1e-6 &&
            abs(viewCenterWorldY - anchorWorldY) < 1e-6
        anchorWorldX = worldX
        anchorWorldY = worldY
        if (wasAtPreviousAnchor) {
            viewCenterWorldX = worldX
            viewCenterWorldY = worldY
        }
    }

    fun recenter() {
        viewCenterWorldX = anchorWorldX
        viewCenterWorldY = anchorWorldY
        exactZoom = 8.0
    }

    fun cycleOpacity() {
        radarOpacity = when {
            radarOpacity >= 0.90f -> 0.50f
            radarOpacity >= 0.70f -> 0.94f
            else -> 0.76f
        }
    }
}

@Composable
fun LiveWeatherRadarDialog(
    weather: LiveWeatherSnapshot?,
    isRefreshing: Boolean,
    errorMessage: String?,
    routeStops: List<Customer>,
    defaultLat: Double,
    defaultLon: Double,
    defaultLocationLabel: String,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val centerLat = weather?.latitude ?: defaultLat
    val centerLon = weather?.longitude ?: defaultLon
    val locationTitle = weather?.locationLabel ?: defaultLocationLabel
    var baseLayer by remember { mutableStateOf(RadarBaseLayer.SATELLITE) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var isFullScreen by remember { mutableStateOf(false) }

    val radarState = remember {
        RadarViewportState(
            initialWorldX = radarLonToWorldX(centerLon),
            initialWorldY = radarLatToWorldY(centerLat)
        )
    }
    LaunchedEffect(centerLat, centerLon) {
        radarState.updateAnchor(
            worldX = radarLonToWorldX(centerLon),
            worldY = radarLatToWorldY(centerLat)
        )
    }

    Dialog(
        onDismissRequest = {
            if (isFullScreen) {
                isFullScreen = false
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = isFullScreen) {
            isFullScreen = false
        }

        if (isFullScreen) {
            // Full-Screen Edge-to-Edge Live Interactive Radar
            Surface(
                shape = RoundedCornerShape(0.dp),
                color = Color(0xFF071326),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("live_weather_radar_fullscreen_container")
            ) {
                LiveNativeRadarMap(
                    centerLat = centerLat,
                    centerLon = centerLon,
                    routeStops = routeStops,
                    baseLayer = baseLayer,
                    refreshNonce = refreshNonce,
                    viewportState = radarState,
                    isFullScreen = true,
                    weather = weather,
                    isRefreshing = isRefreshing,
                    onCycleBaseLayer = { baseLayer = baseLayer.next() },
                    onRefreshRadar = {
                        refreshNonce += 1
                        onRefresh()
                    },
                    onToggleFullScreen = { isFullScreen = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth(0.96f)
                        .fillMaxHeight(0.92f)
                        .testTag("live_weather_radar_dialog")
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        com.example.ui.theme.resolveCardHeroGradientColors(
                                            com.example.ui.theme.LocalAppThemeMode.current,
                                            com.example.ui.theme.LocalIsDarkTheme.current
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Radar,
                                            contentDescription = "Live Weather Radar",
                                            tint = Color(0xFF7DD3FC),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Live Weather Radar",
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 19.sp,
                                                lineHeight = 23.sp
                                            ),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = weather?.let {
                                                "${it.conditionEmoji} ${it.temperatureF}°F ${it.conditionLabel} • $locationTitle"
                                            } ?: locationTitle,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                lineHeight = 19.sp
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFE0F2FE),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            refreshNonce += 1
                                            onRefresh()
                                        },
                                        enabled = !isRefreshing,
                                        modifier = Modifier.testTag("weather_radar_refresh_btn")
                                    ) {
                                        if (isRefreshing) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = "Refresh live weather and radar",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.testTag("weather_radar_close_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Close live weather radar",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Scrollable Body
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Toolbar Row: Map Layer Switcher + Full Screen Launch Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { baseLayer = baseLayer.next() },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("weather_radar_layer_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Layers,
                                        contentDescription = "Switch radar base map layer",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = "Map: ${baseLayer.label}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                FilledTonalButton(
                                    onClick = { isFullScreen = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("weather_radar_fullscreen_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fullscreen,
                                        contentDescription = "Open full screen radar",
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Full Screen",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Live Animated Native Compose Radar Viewport (Zero WebView black-box issues)
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF071326)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                                    .testTag("live_weather_radar_webview_card")
                            ) {
                                LiveNativeRadarMap(
                                    centerLat = centerLat,
                                    centerLon = centerLon,
                                    routeStops = routeStops,
                                    baseLayer = baseLayer,
                                    refreshNonce = refreshNonce,
                                    viewportState = radarState,
                                    isFullScreen = false,
                                    weather = weather,
                                    isRefreshing = isRefreshing,
                                    onCycleBaseLayer = { baseLayer = baseLayer.next() },
                                    onRefreshRadar = {
                                        refreshNonce += 1
                                        onRefresh()
                                    },
                                    onToggleFullScreen = { isFullScreen = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Current Conditions Strip
                            if (weather != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WeatherMetricChip(
                                                icon = Icons.Filled.Thermostat,
                                                label = "Feels Like",
                                                value = "${weather.feelsLikeF}°F",
                                                sub = if (weather.highF != null && weather.lowF != null) "H ${weather.highF}° / L ${weather.lowF}°" else null,
                                                modifier = Modifier.weight(1f)
                                            )
                                            WeatherMetricChip(
                                                icon = Icons.Filled.Umbrella,
                                                label = "Rain Risk",
                                                value = "${weather.rainChancePct ?: 0}%",
                                                sub = "Humidity ${weather.humidityPct}%",
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WeatherMetricChip(
                                                icon = Icons.Filled.Air,
                                                label = "Wind / Gusts",
                                                value = "${weather.windMph} mph",
                                                sub = if (weather.windGustsMph > weather.windMph) "Gusts ${weather.windGustsMph} mph" else "Steady breeze",
                                                modifier = Modifier.weight(1f)
                                            )
                                            WeatherMetricChip(
                                                icon = Icons.Filled.WbSunny,
                                                label = "Peak UV",
                                                value = weather.uvIndexMax?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                                                sub = if ((weather.uvIndexMax ?: 0.0) >= 8.0) "High chlorine burn" else "Normal UV",
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Text(
                                            text = weather.poolsideSafetyNote,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                lineHeight = 20.sp
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else if (!errorMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Could not load live conditions: $errorMessage",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            // Major Live Weather Alerts for Technicians (NOAA / NWS)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Major Live Weather Alerts (NOAA / NWS)",
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val count = weather?.majorAlerts?.size ?: 0
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (count > 0) Color(0xFFDC2626) else Color(0xFF15803D)
                                    ) {
                                        Text(
                                            text = if (count > 0) "$count Active" else "All Clear",
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                val activeAlerts = weather?.majorAlerts.orEmpty()
                                if (activeAlerts.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF15803D).copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("weather_alerts_all_clear")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "All Clear",
                                                tint = Color(0xFF16A34A),
                                                modifier = Modifier.size(26.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = "No Major NWS Weather Alerts Active",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "No active severe storm, flood, tornado, or heat advisories reported for $locationTitle.",
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 19.sp
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    activeAlerts.forEach { alert ->
                                        WeatherAlertDetailCard(alert = alert)
                                    }
                                }
                            }
                        }

                        // Pinned Footer
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            FilledTonalButton(
                                onClick = onDismiss,
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("weather_radar_done_btn")
                            ) {
                                Text(
                                    text = "Done",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun radarLonToWorldX(lon: Double): Double = ((lon + 180.0) / 360.0).coerceIn(0.0, 1.0)

private fun radarLatToWorldY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val rad = Math.toRadians(clamped)
    val sinLat = sin(rad)
    return (0.5 - ln((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * PI)).coerceIn(0.0, 1.0)
}

private fun buildBaseTileUrl(baseLayer: RadarBaseLayer, z: Int, wrappedX: Int, y: Int): String = when (baseLayer) {
    RadarBaseLayer.SATELLITE ->
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$wrappedX"
    RadarBaseLayer.TERRAIN ->
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$z/$y/$wrappedX"
    RadarBaseLayer.STANDARD ->
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$wrappedX"
}

private fun buildOsmFallbackTileUrl(z: Int, wrappedX: Int, y: Int): String =
    "https://tile.openstreetmap.org/$z/$wrappedX/$y.png"

private fun buildSatelliteLabelsTileUrl(z: Int, wrappedX: Int, y: Int): String =
    "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$z/$y/$wrappedX"

private fun buildNexradRadarTileUrl(layer: String, z: Int, wrappedX: Int, y: Int, cacheBucket: Long): String =
    "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/$layer/$z/$wrappedX/$y.png?t=$cacheBucket"

private suspend fun fetchRadarTileIntoStore(
    context: android.content.Context,
    store: RadarTileBitmapStore,
    url: String,
    userAgent: String,
    allowRgb565: Boolean,
    semaphore: Semaphore
): Boolean {
    if (store.get(url) != null) return true
    if (!store.tryStartFetch(url)) return false
    var completed = false
    return try {
        semaphore.withPermit {
            val req = ImageRequest.Builder(context)
                .data(url)
                .size(CoilSize.ORIGINAL)
                .addHeader("User-Agent", userAgent)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .allowRgb565(allowRgb565)
                .build()
            val result = context.imageLoader.execute(req)
            if (result is SuccessResult) {
                val bitmap = withContext(Dispatchers.Default) {
                    val drawable = result.drawable
                    (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap()
                }
                if (!bitmap.isRecycled) {
                    withContext(Dispatchers.Main.immediate) {
                        store.finishSuccess(url, bitmap.asImageBitmap())
                    }
                    completed = true
                    true
                } else {
                    withContext(Dispatchers.Main.immediate) {
                        store.finishFailure(url)
                    }
                    completed = true
                    false
                }
            } else {
                withContext(Dispatchers.Main.immediate) {
                    store.finishFailure(url)
                }
                completed = true
                false
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        if (!completed) {
            store.cancelInFlight(url)
        }
        throw e
    } catch (_: Throwable) {
        if (!completed) {
            withContext(Dispatchers.Main.immediate) {
                store.finishFailure(url)
            }
        }
        false
    }
}

private fun DrawScope.drawCachedTileWithParentFallback(
    store: RadarTileBitmapStore,
    tileZoom: Int,
    wrappedX: Int,
    ty: Int,
    dstOffset: IntOffset,
    dstSize: IntSize,
    alpha: Float,
    urlAtZoom: (z: Int, wx: Int, y: Int) -> String,
    fallbackUrlAtZoom: ((z: Int, wx: Int, y: Int) -> String)? = null
): Boolean {
    val exactPrimary = store.get(urlAtZoom(tileZoom, wrappedX, ty))
        ?: fallbackUrlAtZoom?.let { store.get(it(tileZoom, wrappedX, ty)) }
    if (exactPrimary != null) {
        drawImage(
            image = exactPrimary,
            dstOffset = dstOffset,
            dstSize = dstSize,
            alpha = alpha,
            filterQuality = FilterQuality.Low
        )
        return true
    }

    // Seamless parent-tile fallback while zooming in/out (zero blank flashes)
    val minParentZoom = (tileZoom - 3).coerceAtLeast(4)
    for (pz in (tileZoom - 1) downTo minParentZoom) {
        val shift = tileZoom - pz
        val scale = 1 shl shift
        val px = wrappedX shr shift
        val py = ty shr shift
        val parentBmp = store.get(urlAtZoom(pz, px, py))
            ?: fallbackUrlAtZoom?.let { store.get(it(pz, px, py)) }
        if (parentBmp != null) {
            val subX = wrappedX - (px shl shift)
            val subY = ty - (py shl shift)
            val srcLeft = (parentBmp.width * subX) / scale
            val srcTop = (parentBmp.height * subY) / scale
            val srcRight = (parentBmp.width * (subX + 1)) / scale
            val srcBottom = (parentBmp.height * (subY + 1)) / scale
            drawImage(
                image = parentBmp,
                srcOffset = IntOffset(srcLeft, srcTop),
                srcSize = IntSize((srcRight - srcLeft).coerceAtLeast(1), (srcBottom - srcTop).coerceAtLeast(1)),
                dstOffset = dstOffset,
                dstSize = dstSize,
                alpha = alpha,
                filterQuality = FilterQuality.Low
            )
            return true
        }
    }
    return false
}

@Composable
private fun LiveNativeRadarMap(
    centerLat: Double,
    centerLon: Double,
    routeStops: List<Customer>,
    baseLayer: RadarBaseLayer,
    refreshNonce: Int,
    viewportState: RadarViewportState,
    isFullScreen: Boolean,
    weather: LiveWeatherSnapshot?,
    isRefreshing: Boolean,
    onCycleBaseLayer: () -> Unit,
    onRefreshRadar: () -> Unit,
    onToggleFullScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val userAgent = remember { "RainbowPoolsAndroid/${BuildConfig.VERSION_NAME}" }
    val tileStore = viewportState.tileStore
    val fetchSemaphore = remember { Semaphore(permits = 8) }

    val cacheBucket = remember(refreshNonce) { System.currentTimeMillis() / 300_000L }
    val latestFrameMs = remember(cacheBucket) { cacheBucket * 300_000L }

    LaunchedEffect(refreshNonce) {
        if (refreshNonce > 0) {
            tileStore.clearFailures()
        }
    }

    // Smooth looping animation across the 11 live 5-minute NOAA NEXRAD frames (pauses during active drag/pinch)
    LaunchedEffect(viewportState.isPlaying, viewportState.isInteracting) {
        while (viewportState.isPlaying && !viewportState.isInteracting) {
            delay(850L)
            viewportState.previousFrameIndex = viewportState.frameIndex
            viewportState.frameIndex = (viewportState.frameIndex + 1) % NOAA_NEXRAD_FRAMES.size
        }
    }

    val validStops = remember(routeStops) {
        routeStops.filter {
            it.latitude.isFinite() && it.longitude.isFinite() && (it.latitude != 0.0 || it.longitude != 0.0)
        }.take(30)
    }
    // Precompute normalized Web Mercator coordinates outside 60fps Canvas draw loop
    val hqWorldCoord = remember(centerLat, centerLon) {
        radarLonToWorldX(centerLon) to radarLatToWorldY(centerLat)
    }
    val validStopWorldCoords = remember(validStops) {
        validStops.map { radarLonToWorldX(it.longitude) to radarLatToWorldY(it.latitude) }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(Color(0xFF071326))
            .clipToBounds()
    ) {
        val widthPx = constraints.maxWidth.toDouble().coerceAtLeast(1.0)
        val heightPx = constraints.maxHeight.toDouble().coerceAtLeast(1.0)
        // Standard 256dp slippy map tile size -> crisp readable labels and 3x fewer network requests
        val baseTilePx = with(density) { 256.dp.toPx().toDouble() }
        val clampedZoom = viewportState.exactZoom.coerceIn(4.0, 14.0)
        val tileZoom = floor(clampedZoom + 0.25).toInt().coerceIn(4, 14)
        val worldPx = baseTilePx * 2.0.pow(clampedZoom)
        val tilesAtZoom = 1 shl tileZoom
        val renderedTilePx = worldPx / tilesAtZoom.toDouble()
        val topLeftWorldPxX = viewportState.viewCenterWorldX * worldPx - widthPx / 2.0
        val topLeftWorldPxY = viewportState.viewCenterWorldY * worldPx - heightPx / 2.0

        val minTx = floor(topLeftWorldPxX / renderedTilePx).toInt()
        val maxTx = floor((topLeftWorldPxX + widthPx) / renderedTilePx).toInt()
        val minTy = floor(topLeftWorldPxY / renderedTilePx).toInt().coerceIn(0, tilesAtZoom - 1)
        val maxTy = floor((topLeftWorldPxY + heightPx) / renderedTilePx).toInt().coerceIn(0, tilesAtZoom - 1)

        val visibleTiles = remember(minTx, maxTx, minTy, maxTy, tilesAtZoom) {
            buildList {
                for (tx in minTx..maxTx) {
                    val wrappedX = ((tx % tilesAtZoom) + tilesAtZoom) % tilesAtZoom
                    for (ty in minTy..maxTy) {
                        add(Triple(tx, ty, wrappedX))
                    }
                }
            }
        }

        val activeFrameIdx = viewportState.frameIndex.coerceIn(0, NOAA_NEXRAD_FRAMES.lastIndex)
        val activeFrame = NOAA_NEXRAD_FRAMES[activeFrameIdx]

        // Priority 1: Fetch visible base tiles, Satellite labels, and active radar frame immediately
        LaunchedEffect(baseLayer, tileZoom, minTx, maxTx, minTy, maxTy, cacheBucket, refreshNonce, activeFrameIdx) {
            coroutineScope {
                visibleTiles.map { (_, ty, wrappedX) ->
                    async(Dispatchers.IO) {
                        val primaryBaseUrl = buildBaseTileUrl(baseLayer, tileZoom, wrappedX, ty)
                        val loadedBase = fetchRadarTileIntoStore(
                            context = context,
                            store = tileStore,
                            url = primaryBaseUrl,
                            userAgent = userAgent,
                            allowRgb565 = true,
                            semaphore = fetchSemaphore
                        )
                        if (!loadedBase && baseLayer != RadarBaseLayer.SATELLITE) {
                            fetchRadarTileIntoStore(
                                context = context,
                                store = tileStore,
                                url = buildOsmFallbackTileUrl(tileZoom, wrappedX, ty),
                                userAgent = userAgent,
                                allowRgb565 = true,
                                semaphore = fetchSemaphore
                            )
                        }
                        if (baseLayer == RadarBaseLayer.SATELLITE) {
                            fetchRadarTileIntoStore(
                                context = context,
                                store = tileStore,
                                url = buildSatelliteLabelsTileUrl(tileZoom, wrappedX, ty),
                                userAgent = userAgent,
                                allowRgb565 = false,
                                semaphore = fetchSemaphore
                            )
                        }
                        val activeRadarUrl = buildNexradRadarTileUrl(activeFrame.layer, tileZoom, wrappedX, ty, cacheBucket)
                        fetchRadarTileIntoStore(
                            context = context,
                            store = tileStore,
                            url = activeRadarUrl,
                            userAgent = userAgent,
                            allowRgb565 = false,
                            semaphore = fetchSemaphore
                        )
                    }
                }.awaitAll()
            }
        }

        // Priority 2: Smoothly pre-warm remaining 10 NOAA NEXRAD frames after panning/zooming settles
        LaunchedEffect(tileZoom, minTx, maxTx, minTy, maxTy, cacheBucket, viewportState.isInteracting) {
            if (viewportState.isInteracting) return@LaunchedEffect
            delay(220L)
            for (frameOffset in 1 until NOAA_NEXRAD_FRAMES.size) {
                val targetIdx = (activeFrameIdx + frameOffset) % NOAA_NEXRAD_FRAMES.size
                val frame = NOAA_NEXRAD_FRAMES[targetIdx]
                coroutineScope {
                    visibleTiles.map { (_, ty, wrappedX) ->
                        async(Dispatchers.IO) {
                            val url = buildNexradRadarTileUrl(frame.layer, tileZoom, wrappedX, ty, cacheBucket)
                            fetchRadarTileIntoStore(
                                context = context,
                                store = tileStore,
                                url = url,
                                userAgent = userAgent,
                                allowRgb565 = false,
                                semaphore = fetchSemaphore
                            )
                        }
                    }.awaitAll()
                }
            }
        }

        // Read tileStore.version so status and Canvas re-evaluate cleanly as tiles decode
        val currentTileVersion = tileStore.version
        val loadedBaseCount = remember(currentTileVersion, baseLayer, tileZoom, visibleTiles) {
            visibleTiles.count { (_, ty, wrappedX) ->
                val primary = buildBaseTileUrl(baseLayer, tileZoom, wrappedX, ty)
                tileStore.get(primary) != null || (
                    baseLayer != RadarBaseLayer.SATELLITE &&
                        tileStore.get(buildOsmFallbackTileUrl(tileZoom, wrappedX, ty)) != null
                    )
            }
        }
        val failedBaseCount = remember(currentTileVersion, baseLayer, tileZoom, visibleTiles) {
            visibleTiles.count { (_, ty, wrappedX) ->
                val primary = buildBaseTileUrl(baseLayer, tileZoom, wrappedX, ty)
                if (baseLayer == RadarBaseLayer.SATELLITE) {
                    tileStore.hasFailed(primary)
                } else {
                    tileStore.hasFailed(primary) && tileStore.hasFailed(buildOsmFallbackTileUrl(tileZoom, wrappedX, ty))
                }
            }
        }

        // Single GPU-accelerated Canvas for base map, labels, zero-flicker NEXRAD radar, and route pins
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(baseTilePx, viewportState) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        viewportState.isInteracting = true
                        var hasLockedGesture = false
                        var accumPanX = 0f
                        var accumPanY = 0f
                        try {
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)

                                if (!hasLockedGesture) {
                                    accumPanX += panChange.x
                                    accumPanY += panChange.y
                                    if (pressedCount >= 2 || abs(accumPanX) > 3f || abs(accumPanY) > 3f || abs(zoomChange - 1f) > 0.005f) {
                                        hasLockedGesture = true
                                    }
                                }

                                if (hasLockedGesture && (panChange != Offset.Zero || zoomChange != 1f)) {
                                    val vw = size.width.toDouble().coerceAtLeast(1.0)
                                    val vh = size.height.toDouble().coerceAtLeast(1.0)
                                    val oldZoom = viewportState.exactZoom.coerceIn(4.0, 14.0)
                                    val oldWorldPx = baseTilePx * 2.0.pow(oldZoom)
                                    val safeZoomFactor = zoomChange.toDouble().coerceIn(0.65, 1.5)
                                    val zoomDelta = if (pressedCount >= 2 && abs(safeZoomFactor - 1.0) > 0.0005) {
                                        ln(safeZoomFactor) / ln(2.0)
                                    } else {
                                        0.0
                                    }
                                    val newZoom = (oldZoom + zoomDelta).coerceIn(4.0, 14.0)
                                    val newWorldPx = baseTilePx * 2.0.pow(newZoom)

                                    if (zoomDelta != 0.0 && centroid != Offset.Unspecified) {
                                        val anchorWorldX = viewportState.viewCenterWorldX + (centroid.x - vw / 2.0) / oldWorldPx
                                        val anchorWorldY = viewportState.viewCenterWorldY + (centroid.y - vh / 2.0) / oldWorldPx
                                        val nextX = anchorWorldX - (centroid.x + panChange.x - vw / 2.0) / newWorldPx
                                        val nextY = anchorWorldY - (centroid.y + panChange.y - vh / 2.0) / newWorldPx
                                        viewportState.exactZoom = newZoom
                                        viewportState.viewCenterWorldX = ((nextX % 1.0) + 1.0) % 1.0
                                        viewportState.viewCenterWorldY = nextY.coerceIn(0.05, 0.95)
                                    } else {
                                        viewportState.exactZoom = newZoom
                                        viewportState.viewCenterWorldX = (((viewportState.viewCenterWorldX - panChange.x / newWorldPx) % 1.0) + 1.0) % 1.0
                                        viewportState.viewCenterWorldY = (viewportState.viewCenterWorldY - panChange.y / newWorldPx).coerceIn(0.05, 0.95)
                                    }

                                    // Consume movement so parent verticalScroll never hijacks map panning
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            viewportState.isInteracting = false
                        }
                    }
                }
        ) {
            // Observe tileStore.version inside DrawScope so redraws stay isolated to Canvas
            @Suppress("UNUSED_VARIABLE")
            val redrawToken = tileStore.version

            // Subtle dark-navy nautical grid while tiles stream in
            val gridColor = Color(0xFF1E3A5F).copy(alpha = 0.45f)
            val stepX = size.width / 6f
            val stepY = size.height / 5f
            for (i in 1..5) {
                drawLine(gridColor, Offset(stepX * i, 0f), Offset(stepX * i, size.height), strokeWidth = 1f)
            }
            for (j in 1..4) {
                drawLine(gridColor, Offset(0f, stepY * j), Offset(size.width, stepY * j), strokeWidth = 1f)
            }

            val osmFallbackFn: ((Int, Int, Int) -> String)? =
                if (baseLayer != RadarBaseLayer.SATELLITE) ::buildOsmFallbackTileUrl else null

            // 1. Base Map Layer + Satellite Reference Labels (seamless parent-tile fallback, zero seams)
            visibleTiles.forEach { (tx, ty, wrappedX) ->
                val left = floor(tx * renderedTilePx - topLeftWorldPxX).toInt()
                val top = floor(ty * renderedTilePx - topLeftWorldPxY).toInt()
                val right = floor((tx + 1) * renderedTilePx - topLeftWorldPxX).toInt()
                val bottom = floor((ty + 1) * renderedTilePx - topLeftWorldPxY).toInt()
                val dstOffset = IntOffset(left, top)
                val dstSize = IntSize((right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))

                drawCachedTileWithParentFallback(
                    store = tileStore,
                    tileZoom = tileZoom,
                    wrappedX = wrappedX,
                    ty = ty,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    alpha = 1f,
                    urlAtZoom = { z, wx, y -> buildBaseTileUrl(baseLayer, z, wx, y) },
                    fallbackUrlAtZoom = osmFallbackFn
                )

                if (baseLayer == RadarBaseLayer.SATELLITE) {
                    drawCachedTileWithParentFallback(
                        store = tileStore,
                        tileZoom = tileZoom,
                        wrappedX = wrappedX,
                        ty = ty,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        alpha = 0.88f,
                        urlAtZoom = ::buildSatelliteLabelsTileUrl
                    )
                }
            }

            // 2. Zero-Flicker Animated NOAA NEXRAD Precipitation Radar Layer
            val radarAlpha = viewportState.radarOpacity.coerceIn(0.15f, 1f)
            visibleTiles.forEach { (tx, ty, wrappedX) ->
                val left = floor(tx * renderedTilePx - topLeftWorldPxX).toInt()
                val top = floor(ty * renderedTilePx - topLeftWorldPxY).toInt()
                val right = floor((tx + 1) * renderedTilePx - topLeftWorldPxX).toInt()
                val bottom = floor((ty + 1) * renderedTilePx - topLeftWorldPxY).toInt()
                val dstOffset = IntOffset(left, top)
                val dstSize = IntSize((right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))

                val activeRadarBmp = tileStore.get(
                    buildNexradRadarTileUrl(activeFrame.layer, tileZoom, wrappedX, ty, cacheBucket)
                )
                if (activeRadarBmp != null) {
                    drawImage(
                        image = activeRadarBmp,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        alpha = radarAlpha,
                        filterQuality = FilterQuality.Low
                    )
                } else {
                    // Keep the most recent decoded frame at this zoom visible (zero blanking/strobing)
                    var drewCachedFrame = false
                    for (backStep in 1 until NOAA_NEXRAD_FRAMES.size) {
                        val fallbackIdx = (activeFrameIdx - backStep + NOAA_NEXRAD_FRAMES.size) % NOAA_NEXRAD_FRAMES.size
                        val fallbackBmp = tileStore.get(
                            buildNexradRadarTileUrl(NOAA_NEXRAD_FRAMES[fallbackIdx].layer, tileZoom, wrappedX, ty, cacheBucket)
                        )
                        if (fallbackBmp != null) {
                            drawImage(
                                image = fallbackBmp,
                                dstOffset = dstOffset,
                                dstSize = dstSize,
                                alpha = radarAlpha,
                                filterQuality = FilterQuality.Low
                            )
                            drewCachedFrame = true
                            break
                        }
                    }
                    if (!drewCachedFrame) {
                        // Fall back to parent zoom radar tile while zooming in/out
                        drawCachedTileWithParentFallback(
                            store = tileStore,
                            tileZoom = tileZoom,
                            wrappedX = wrappedX,
                            ty = ty,
                            dstOffset = dstOffset,
                            dstSize = dstSize,
                            alpha = radarAlpha,
                            urlAtZoom = { z, wx, y -> buildNexradRadarTileUrl(activeFrame.layer, z, wx, y, cacheBucket) }
                        )
                    }
                }
            }

            // 3. HQ Service Area Pin & Daily Route Stop Markers (precomputed Mercator coords)
            val hqX = (hqWorldCoord.first * worldPx - topLeftWorldPxX).toFloat()
            val hqY = (hqWorldCoord.second * worldPx - topLeftWorldPxY).toFloat()

            validStopWorldCoords.forEach { (wx, wy) ->
                val sx = (wx * worldPx - topLeftWorldPxX).toFloat()
                val sy = (wy * worldPx - topLeftWorldPxY).toFloat()
                if (sx in -20f..(size.width + 20f) && sy in -20f..(size.height + 20f)) {
                    drawCircle(
                        color = Color(0xFF082F49),
                        radius = 5.5.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = Color(0xFF38BDF8),
                        radius = 4.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }
            }

            if (hqX in -30f..(size.width + 30f) && hqY in -30f..(size.height + 30f)) {
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = 0.28f),
                    radius = 15.dp.toPx(),
                    center = Offset(hqX, hqY)
                )
                drawCircle(
                    color = Color(0xFF0284C7),
                    radius = 7.dp.toPx(),
                    center = Offset(hqX, hqY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(hqX, hqY),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Top HUD Overlay (Inset-safe in Full-Screen mode)
        val loadedBaseTiles = loadedBaseCount
        val statusLabel = when {
            loadedBaseTiles > 0 -> if (isFullScreen) "LIVE RADAR" else "LIVE NOAA NEXRAD"
            failedBaseCount >= visibleTiles.size && visibleTiles.isNotEmpty() -> "OFFLINE • CHECK SIGNAL"
            else -> "LOADING RADAR..."
        }

        if (isFullScreen) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Fullscreen floating header bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE606142E),
                    border = BorderStroke(1.dp, Color(0x667DD3FC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (loadedBaseTiles > 0) Color(0xFF22C55E) else Color(0xFF38BDF8))
                            )
                            Column {
                                Text(
                                    text = statusLabel,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF7DD3FC),
                                    maxLines = 1
                                )
                                val weatherSummary = weather?.let {
                                    "${it.conditionEmoji} ${it.temperatureF}°F ${it.conditionLabel}"
                                }
                                if (!weatherSummary.isNullOrBlank()) {
                                    Text(
                                        text = weatherSummary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = onCycleBaseLayer,
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0A3D7A),
                                border = BorderStroke(1.dp, Color(0x667DD3FC)),
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .testTag("weather_radar_fullscreen_layer_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Layers,
                                        contentDescription = "Switch radar base map layer",
                                        tint = Color(0xFFE0F2FE),
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = baseLayer.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }

                            IconButton(
                                onClick = onRefreshRadar,
                                enabled = !isRefreshing,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("weather_radar_fullscreen_refresh_btn")
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Refresh live radar",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Surface(
                                onClick = onToggleFullScreen,
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0284C7),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("weather_radar_exit_fullscreen_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Filled.FullscreenExit,
                                        contentDescription = "Exit full screen radar",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Second Row: High-Contrast Reflectivity Legend + HUD Toggle & Opacity pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xD906142E),
                        border = BorderStroke(1.dp, Color(0x4D7DD3FC)),
                        modifier = Modifier.testTag("radar_live_status_badge")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text("Light", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF38BDF8),
                                                Color(0xFF22C55E),
                                                Color(0xFFFACC15),
                                                Color(0xFFF97316),
                                                Color(0xFFEF4444)
                                            )
                                        )
                                    )
                            )
                            Text("Severe", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = { viewportState.showWeatherHud = !viewportState.showWeatherHud },
                            shape = RoundedCornerShape(10.dp),
                            color = if (viewportState.showWeatherHud) Color(0xE60284C7) else Color(0xD906142E),
                            border = BorderStroke(
                                1.dp,
                                if (viewportState.showWeatherHud) Color(0xB3BAE6FD) else Color(0x4D7DD3FC)
                            ),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("weather_radar_hud_toggle_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (viewportState.showWeatherHud) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                    contentDescription = if (viewportState.showWeatherHud) "Hide weather telemetry HUD" else "Show weather telemetry HUD",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (viewportState.showWeatherHud) "HUD: On" else "HUD: Off",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            onClick = { viewportState.cycleOpacity() },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xD906142E),
                            border = BorderStroke(1.dp, Color(0x4D7DD3FC)),
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${(viewportState.radarOpacity * 100).roundToInt()}%",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFBAE6FD)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Card-Mode Top-Left Live Status Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xE006142E),
                border = BorderStroke(1.dp, Color(0x557DD3FC)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .testTag("radar_live_status_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (loadedBaseTiles > 0) Color(0xFF22C55E) else Color(0xFF38BDF8))
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF7DD3FC)
                    )
                }
            }

            // Card-Mode Top-Right Reflectivity Legend
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xE006142E),
                border = BorderStroke(1.dp, Color(0x557DD3FC)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("Light", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF38BDF8),
                                        Color(0xFF22C55E),
                                        Color(0xFFFACC15),
                                        Color(0xFFF97316),
                                        Color(0xFFEF4444)
                                    )
                                )
                            )
                    )
                    Text("Severe", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                }
            }
        }

        // Right-Edge Zoom, Recenter, Opacity & Fullscreen Controls
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = if (isFullScreen) 10.dp else 6.dp)
        ) {
            RadarMapControlChip(
                icon = Icons.Filled.Add,
                contentDescription = "Zoom in radar",
                onClick = { viewportState.exactZoom = (viewportState.exactZoom + 1.0).coerceAtMost(14.0) }
            )
            RadarMapControlChip(
                icon = Icons.Filled.Remove,
                contentDescription = "Zoom out radar",
                onClick = { viewportState.exactZoom = (viewportState.exactZoom - 1.0).coerceAtLeast(4.0) }
            )
            RadarMapControlChip(
                icon = Icons.Filled.MyLocation,
                contentDescription = "Recenter radar on service area",
                onClick = { viewportState.recenter() }
            )
            if (isFullScreen) {
                RadarMapControlChip(
                    icon = Icons.Filled.Opacity,
                    contentDescription = "Adjust radar overlay opacity",
                    onClick = { viewportState.cycleOpacity() }
                )
            } else {
                RadarMapControlChip(
                    icon = Icons.Filled.Fullscreen,
                    contentDescription = "Expand radar to full screen",
                    onClick = onToggleFullScreen,
                    testTag = "weather_radar_map_fullscreen_btn"
                )
            }
        }

        // Bottom Stack: Toggle-able Full-Screen Weather Telemetry HUD + Timeline HUD
        val frameTimeFormatter = remember { SimpleDateFormat("h:mm a", Locale.US) }
        val frameTimeLabel = remember(viewportState.frameIndex, latestFrameMs) {
            val f = NOAA_NEXRAD_FRAMES[viewportState.frameIndex.coerceIn(0, NOAA_NEXRAD_FRAMES.lastIndex)]
            val d = Date(latestFrameMs - f.offsetMin * 60_000L)
            val tStr = frameTimeFormatter.format(d)
            if (f.offsetMin == 0) "LIVE $tStr" else tStr
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(if (isFullScreen) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = if (isFullScreen) 12.dp else 8.dp, vertical = if (isFullScreen) 12.dp else 8.dp)
        ) {
            if (isFullScreen && weather != null) {
                AnimatedVisibility(
                    visible = viewportState.showWeatherHud,
                    enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 3 } +
                        scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.96f),
                    exit = fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 3 } +
                        scaleOut(tween(190, easing = FastOutSlowInEasing), targetScale = 0.96f)
                ) {
                    FullscreenWeatherTelemetryHud(
                        weather = weather,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weather_radar_fullscreen_hud")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xE606142E),
                border = BorderStroke(1.dp, Color(0x667DD3FC)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("radar_timeline_hud")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Surface(
                        onClick = { viewportState.isPlaying = !viewportState.isPlaying },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0284C7),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("radar_play_pause_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (viewportState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (viewportState.isPlaying) "Pause radar animation" else "Play radar animation",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (viewportState.isPlaying) "Pause" else "Play",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                    Slider(
                        value = viewportState.frameIndex.toFloat(),
                        onValueChange = { v ->
                            viewportState.isPlaying = false
                            viewportState.previousFrameIndex = viewportState.frameIndex
                            viewportState.frameIndex = v.roundToInt().coerceIn(0, NOAA_NEXRAD_FRAMES.lastIndex)
                        },
                        valueRange = 0f..NOAA_NEXRAD_FRAMES.lastIndex.toFloat(),
                        steps = NOAA_NEXRAD_FRAMES.size - 2,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF38BDF8),
                            activeTrackColor = Color(0xFF38BDF8),
                            inactiveTrackColor = Color(0xFF334155)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                    )
                    Text(
                        text = frameTimeLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFE0F2FE),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private enum class RadarHudAlertLevel { NORMAL, WARN, CRITICAL }

@Composable
private fun FullscreenWeatherTelemetryHud(
    weather: LiveWeatherSnapshot,
    modifier: Modifier = Modifier
) {
    val tempLevel = when {
        weather.temperatureF >= 95 || weather.temperatureF <= 36 -> RadarHudAlertLevel.CRITICAL
        weather.temperatureF >= 90 || weather.temperatureF <= 42 -> RadarHudAlertLevel.WARN
        else -> RadarHudAlertLevel.NORMAL
    }
    val rainPct = weather.rainChancePct ?: 0
    val rainLevel = when {
        rainPct >= 70 -> RadarHudAlertLevel.CRITICAL
        rainPct >= 45 -> RadarHudAlertLevel.WARN
        else -> RadarHudAlertLevel.NORMAL
    }
    val windLevel = when {
        weather.windMph >= 25 || weather.windGustsMph >= 35 -> RadarHudAlertLevel.CRITICAL
        weather.windMph >= 18 || weather.windGustsMph >= 25 -> RadarHudAlertLevel.WARN
        else -> RadarHudAlertLevel.NORMAL
    }
    val uvVal = weather.uvIndexMax ?: 0.0
    val uvLevel = when {
        uvVal >= 10.0 -> RadarHudAlertLevel.CRITICAL
        uvVal >= 8.0 -> RadarHudAlertLevel.WARN
        else -> RadarHudAlertLevel.NORMAL
    }

    val hasAnyPulseAlert = tempLevel != RadarHudAlertLevel.NORMAL ||
        rainLevel != RadarHudAlertLevel.NORMAL ||
        windLevel != RadarHudAlertLevel.NORMAL ||
        uvLevel != RadarHudAlertLevel.NORMAL ||
        weather.majorAlerts.isNotEmpty()

    // Zero idle animation overhead when conditions are calm
    val pulsePhase = if (hasAnyPulseAlert) {
        val infiniteTransition = rememberInfiniteTransition(label = "radarHudAlertPulse")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "radarHudPulsePhase"
        )
        animated
    } else {
        0f
    }

    val hudBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE306142E),
        border = BorderStroke(1.dp, hudBorderColor),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadarHudMetricPill(
                    icon = Icons.Filled.Thermostat,
                    iconTint = Color(0xFF38BDF8),
                    label = "TEMP",
                    value = "${weather.temperatureF}°F",
                    sub = "Feels ${weather.feelsLikeF}°",
                    alertLevel = tempLevel,
                    pulsePhase = pulsePhase,
                    modifier = Modifier.weight(1f)
                )
                RadarHudMetricPill(
                    icon = Icons.Filled.Umbrella,
                    iconTint = Color(0xFF60A5FA),
                    label = "RAIN",
                    value = "$rainPct%",
                    sub = "RH ${weather.humidityPct}%",
                    alertLevel = rainLevel,
                    pulsePhase = pulsePhase,
                    modifier = Modifier.weight(1f)
                )
                RadarHudMetricPill(
                    icon = Icons.Filled.Air,
                    iconTint = Color(0xFF34D399),
                    label = "WIND",
                    value = "${weather.windMph} mph",
                    sub = if (weather.windGustsMph > weather.windMph) "G ${weather.windGustsMph}" else "Steady",
                    alertLevel = windLevel,
                    pulsePhase = pulsePhase,
                    modifier = Modifier.weight(1f)
                )
                RadarHudMetricPill(
                    icon = Icons.Filled.WbSunny,
                    iconTint = Color(0xFFFBBF24),
                    label = "UV",
                    value = weather.uvIndexMax?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                    sub = if (uvVal >= 8.0) "High" else "Normal",
                    alertLevel = uvLevel,
                    pulsePhase = pulsePhase,
                    modifier = Modifier.weight(1f)
                )
            }
            if (weather.majorAlerts.isNotEmpty()) {
                val lead = weather.majorAlerts.first()
                val alertBgAlpha = 0.80f + 0.16f * pulsePhase
                val alertBorderAlpha = 0.55f + 0.40f * pulsePhase
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF991B1B).copy(alpha = alertBgAlpha))
                        .border(1.dp, Color(0xFFFCA5A5).copy(alpha = alertBorderAlpha), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Active weather alert",
                        tint = Color(0xFFFEF08A),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (weather.majorAlerts.size > 1) {
                            "${lead.event} (+${weather.majorAlerts.size - 1} more)"
                        } else {
                            lead.event
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RadarHudMetricPill(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sub: String,
    alertLevel: RadarHudAlertLevel = RadarHudAlertLevel.NORMAL,
    pulsePhase: Float = 0f,
    modifier: Modifier = Modifier
) {
    val pillBg = when (alertLevel) {
        RadarHudAlertLevel.CRITICAL -> Color(0xFF7F1D1D).copy(alpha = 0.56f + 0.22f * pulsePhase)
        RadarHudAlertLevel.WARN -> Color(0xFF78350F).copy(alpha = 0.50f + 0.16f * pulsePhase)
        RadarHudAlertLevel.NORMAL -> Color(0x5A0F294D)
    }
    val pillBorder = when (alertLevel) {
        RadarHudAlertLevel.CRITICAL -> Color(0xFFFCA5A5).copy(alpha = 0.55f + 0.42f * pulsePhase)
        RadarHudAlertLevel.WARN -> Color(0xFFFCD34D).copy(alpha = 0.45f + 0.35f * pulsePhase)
        RadarHudAlertLevel.NORMAL -> Color(0x2E7DD3FC)
    }
    val labelColor = when (alertLevel) {
        RadarHudAlertLevel.CRITICAL -> Color(0xFFFECACA)
        RadarHudAlertLevel.WARN -> Color(0xFFFDE68A)
        RadarHudAlertLevel.NORMAL -> Color(0xFF93C5FD)
    }
    val effectiveIconTint = when (alertLevel) {
        RadarHudAlertLevel.CRITICAL -> Color(0xFFFCA5A5)
        RadarHudAlertLevel.WARN -> Color(0xFFFCD34D)
        RadarHudAlertLevel.NORMAL -> iconTint
    }

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(pillBg)
            .border(1.dp, pillBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = effectiveIconTint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = labelColor,
                maxLines = 1
            )
            if (alertLevel != RadarHudAlertLevel.NORMAL) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (alertLevel == RadarHudAlertLevel.CRITICAL) {
                                Color(0xFFEF4444).copy(alpha = 0.65f + 0.35f * pulsePhase)
                            } else {
                                Color(0xFFF59E0B).copy(alpha = 0.65f + 0.35f * pulsePhase)
                            }
                        )
                )
            }
        }
        Text(
            text = value,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RadarMapControlChip(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xE006142E),
            border = BorderStroke(1.dp, Color(0x597DD3FC)),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color(0xFFE0F2FE),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun WeatherMetricChip(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        lineHeight = 25.sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (!sub.isNullOrBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherAlertDetailCard(alert: WeatherAlertItem) {
    var expanded by remember(alert.id) { mutableStateOf(false) }
    val accent = when (alert.severity) {
        WeatherAlertSeverity.EXTREME -> Color(0xFFDC2626)
        WeatherAlertSeverity.SEVERE -> Color(0xFFEA580C)
        WeatherAlertSeverity.MODERATE -> Color(0xFFD97706)
        WeatherAlertSeverity.MINOR -> Color(0xFF0284C7)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.11f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent
                    ) {
                        Text(
                            text = alert.severity.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = alert.event,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse alert" else "Expand alert",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            if (alert.expiresDisplay.isNotBlank() || alert.areaDesc.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        alert.expiresDisplay.takeIf { it.isNotBlank() }?.let { "Until $it" },
                        alert.areaDesc.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 4 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = alert.headline,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp
                ),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) 12 else 2,
                overflow = TextOverflow.Ellipsis
            )

            if (expanded) {
                if (alert.instruction.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Safety Action for Field Techs",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = alert.instruction,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (alert.description.isNotBlank()) {
                    Text(
                        text = alert.description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

internal fun buildInteractiveRadarHtml(
    centerLat: Double,
    centerLon: Double,
    locationLabel: String,
    routeStops: List<Customer>,
    isDark: Boolean
): String {
    val stopsJson = JSONArray()
    routeStops.filter { it.latitude.isFinite() && it.longitude.isFinite() && (it.latitude != 0.0 || it.longitude != 0.0) }
        .take(30)
        .forEach { stop ->
            stopsJson.put(
                JSONObject().apply {
                    put("name", stop.name)
                    put("lat", stop.latitude)
                    put("lon", stop.longitude)
                }
            )
        }
    val safeLabel = JSONObject.quote(locationLabel)
    val standardTileUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"

    return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<link rel="stylesheet" href="./leaflet.css" />
<style>
  html, body { margin:0; padding:0; width:100%; height:100vh; min-height:320px; overflow:hidden; background:#071326; font-family:system-ui,-apple-system,sans-serif; color:#f8fafc; }
  #radar-map { position:fixed; inset:0; width:100%; height:100vh; min-height:320px; }
  .radar-hud {
    position:fixed; left:8px; right:8px; bottom:8px; z-index:900;
    background:rgba(6, 20, 46, 0.88); border:1px solid rgba(125,211,252,0.35);
    border-radius:12px; padding:7px 10px; display:flex; align-items:center; gap:8px;
    backdrop-filter:blur(6px);
  }
  .radar-btn {
    border:none; border-radius:8px; background:#0284c7; color:#fff; font-weight:800;
    font-size:11.5px; padding:6px 10px; cursor:pointer; white-space:nowrap;
  }
  .radar-slider { flex:1; accent-color:#38bdf8; }
  .radar-time { font-size:11px; font-weight:800; color:#bae6fd; white-space:nowrap; min-width:86px; text-align:right; }
  .radar-legend {
    position:fixed; top:8px; right:8px; z-index:900;
    background:rgba(6, 20, 46, 0.84); border:1px solid rgba(125,211,252,0.3);
    border-radius:9px; padding:4px 8px; font-size:10px; font-weight:700; color:#e0f2fe;
    display:flex; align-items:center; gap:6px;
  }
  .legend-bar {
    width:58px; height:7px; border-radius:4px;
    background:linear-gradient(90deg, #38bdf8 0%, #22c55e 35%, #facc15 65%, #f97316 82%, #ef4444 100%);
  }
  .radar-status {
    position:fixed; top:8px; left:8px; z-index:900;
    background:rgba(6, 20, 46, 0.84); border:1px solid rgba(125,211,252,0.3);
    border-radius:9px; padding:4px 8px; font-size:10.5px; font-weight:700; color:#7dd3fc;
  }
</style>
</head>
<body>
  <div id="radar-map"></div>
  <div id="radar-status" class="radar-status">LIVE NOAA NEXRAD</div>
  <div class="radar-legend"><span>Light</span><span class="legend-bar"></span><span>Severe</span></div>
  <div class="radar-hud">
    <button id="radar-play-btn" class="radar-btn" type="button">Pause</button>
    <input id="radar-range" class="radar-slider" type="range" min="0" max="10" value="10" />
    <span id="radar-time" class="radar-time">LIVE</span>
  </div>
  <script src="./leaflet.js"></script>
  <script>
    (function() {
      const centerLat = $centerLat;
      const centerLon = $centerLon;
      const locationLabel = $safeLabel;
      const stops = $stopsJson;
      const statusEl = document.getElementById("radar-status");
      const timeEl = document.getElementById("radar-time");
      const rangeEl = document.getElementById("radar-range");
      const playBtn = document.getElementById("radar-play-btn");

      const map = L.map("radar-map", { zoomControl: false, attributionControl: false }).setView([centerLat, centerLon], 9);

      let baseLayer = null;
      let refLabelLayer = null;
      let activeRadarLayer = null;

      window.__setRadarBaseLayer = function(mode) {
        const key = String(mode || "satellite").toLowerCase();
        if (baseLayer) { try { map.removeLayer(baseLayer); } catch (e) {} baseLayer = null; }
        if (refLabelLayer) { try { map.removeLayer(refLabelLayer); } catch (e) {} refLabelLayer = null; }

        if (key === "satellite") {
          baseLayer = L.tileLayer("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}", { maxZoom: 17 }).addTo(map);
          refLabelLayer = L.tileLayer("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}", { maxZoom: 17, opacity: 0.85 }).addTo(map);
        } else if (key === "terrain") {
          baseLayer = L.tileLayer("https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}", { maxZoom: 18 }).addTo(map);
        } else {
          baseLayer = L.tileLayer("$standardTileUrl", { maxZoom: 18 }).addTo(map);
        }
        if (activeRadarLayer && typeof activeRadarLayer.bringToFront === "function") {
          activeRadarLayer.bringToFront();
        }
      };

      window.__setRadarBaseLayer("satellite");
      setTimeout(() => { try { map.invalidateSize(true); } catch (e) {} }, 120);

      L.circleMarker([centerLat, centerLon], {
        radius: 7, color: "#ffffff", weight: 2, fillColor: "#0284c7", fillOpacity: 1
      }).bindPopup("<strong>HQ / Service Area</strong><br/>" + locationLabel).addTo(map);

      stops.forEach(s => {
        L.circleMarker([s.lat, s.lon], {
          radius: 4.5, color: "#082f49", weight: 1.2, fillColor: "#38bdf8", fillOpacity: 0.9
        }).bindPopup(s.name).addTo(map);
      });

      const cacheBucket = Math.floor(Date.now() / 300000);
      const latestFrameMs = cacheBucket * 300000;
      const frames = [
        { layer: "nexrad-n0q-900913-m50m", offsetMin: 50 },
        { layer: "nexrad-n0q-900913-m45m", offsetMin: 45 },
        { layer: "nexrad-n0q-900913-m40m", offsetMin: 40 },
        { layer: "nexrad-n0q-900913-m35m", offsetMin: 35 },
        { layer: "nexrad-n0q-900913-m30m", offsetMin: 30 },
        { layer: "nexrad-n0q-900913-m25m", offsetMin: 25 },
        { layer: "nexrad-n0q-900913-m20m", offsetMin: 20 },
        { layer: "nexrad-n0q-900913-m15m", offsetMin: 15 },
        { layer: "nexrad-n0q-900913-m10m", offsetMin: 10 },
        { layer: "nexrad-n0q-900913-m05m", offsetMin: 5 },
        { layer: "nexrad-n0q-900913", offsetMin: 0 }
      ];
      const frameLayers = new Array(frames.length).fill(null);
      let frameIdx = frames.length - 1;
      let playing = true;
      let timer = null;

      function getOrCreateFrameLayer(idx) {
        if (!frameLayers[idx]) {
          const f = frames[idx];
          const url = "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/" + f.layer + "/{z}/{x}/{y}.png?t=" + cacheBucket;
          frameLayers[idx] = L.tileLayer(url, {
            opacity: 0,
            maxNativeZoom: 14,
            maxZoom: 18,
            zIndex: 450,
            transparent: true
          }).addTo(map);
        }
        return frameLayers[idx];
      }

      function renderFrame(idx) {
        if (!frames.length) return;
        const nextIdx = ((idx % frames.length) + frames.length) % frames.length;
        if (activeRadarLayer) {
          activeRadarLayer.setOpacity(0);
        }
        const nextLayer = getOrCreateFrameLayer(nextIdx);
        nextLayer.setOpacity(0.72);
        if (typeof nextLayer.bringToFront === "function") nextLayer.bringToFront();
        activeRadarLayer = nextLayer;
        frameIdx = nextIdx;

        rangeEl.value = String(frameIdx);
        const f = frames[frameIdx];
        const d = new Date(latestFrameMs - f.offsetMin * 60000);
        const tStr = d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
        timeEl.textContent = f.offsetMin === 0 ? ("LIVE " + tStr) : tStr;
      }

      function startLoop() {
        stopLoop();
        timer = setInterval(() => {
          if (playing && frames.length > 1) renderFrame(frameIdx + 1);
        }, 750);
      }
      function stopLoop() {
        if (timer) { clearInterval(timer); timer = null; }
      }

      playBtn.addEventListener("click", () => {
        playing = !playing;
        playBtn.textContent = playing ? "Pause" : "Play";
      });
      rangeEl.addEventListener("input", () => {
        playing = false;
        playBtn.textContent = "Play";
        renderFrame(Number(rangeEl.value) || 0);
      });

      rangeEl.max = String(frames.length - 1);
      statusEl.textContent = "LIVE NOAA NEXRAD";
      renderFrame(frames.length - 1);
      startLoop();
    })();
  </script>
</body>
</html>
    """.trimIndent()
}
