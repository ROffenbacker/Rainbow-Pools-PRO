package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class GpsWaypoint(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val speedMph: Float = 0f,
    val accuracyMeters: Float = 0f
)

enum class GpsCloudSharingStatus(val label: String) {
    OFF("Location Sharing Off"),
    LOCAL_ONLY("Local Odometer Only"),
    LIVE_SHARED("Live Dispatch Sharing Active"),
    RETRY_QUEUED("Cloud Upload Retry Queued")
}

enum class WaypointRetentionPreset(
    val label: String,
    val maxWaypoints: Int,
    val retentionWindowMinutes: Int
) {
    COMPACT("Compact (2h • 250 pts)", 250, 120),
    STANDARD("Standard (4h • 500 pts)", 500, 240),
    EXTENDED("Full Shift (8h • 1,000 pts)", 1000, 480)
}

data class RouteTrackingState(
    val isTracking: Boolean = false,
    val technicianId: String = "tech_1",
    val technicianName: String = "Robert Offenbacker",
    val currentLat: Double = 27.9897,
    val currentLng: Double = -82.2789,
    val currentSpeedMph: Float = 0f,
    val totalDistanceMiles: Double = 0.0,
    val startTimeMillis: Long = 0L,
    val waypoints: List<GpsWaypoint> = emptyList(),
    val totalWaypointsRecorded: Int = 0,
    val maxRetainedWaypoints: Int = WaypointRetentionPreset.STANDARD.maxWaypoints,
    val retentionWindowMinutes: Int = WaypointRetentionPreset.STANDARD.retentionWindowMinutes,
    val isLocationSharingEnabled: Boolean = true,
    val cloudSharingStatus: GpsCloudSharingStatus = GpsCloudSharingStatus.OFF,
    val lastSuccessfulCloudSyncMillis: Long = 0L,
    val pendingUploadRetries: Int = 0,
    val lastUpdatedMillis: Long = 0L
) {
    val durationMinutes: Long
        get() = if (startTimeMillis > 0L) (System.currentTimeMillis() - startTimeMillis) / 60000L else 0L
}

/**
 * Foreground Service for background technician route recording and real-time GPS tracking.
 * Uses immutable technician IDs for Firestore document keys, updates throttle timestamps only after
 * confirmed upload success, retries failed uploads with backoff, and enforces bounded waypoint retention.
 */
class RouteTrackingService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private var lastLocation: Location? = null
    private var lastCloudSyncMillis: Long = 0L
    private var lastCloudSyncLocation: Location? = null
    private val isCloudUploadInFlight = AtomicBoolean(false)
    private var retryUploadJob: Job? = null
    private var pendingRetryLocation: Location? = null
    private var pendingRetryMiles: Double = 0.0
    private var pendingRetrySpeedMph: Float = 0f

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                onNewLocation(loc)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        return when (action) {
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
                START_NOT_STICKY
            }
            ACTION_START -> {
                val techName = intent?.getStringExtra(EXTRA_TECH_NAME) ?: "Robert Offenbacker"
                val techId = intent?.getStringExtra(EXTRA_TECH_ID).orEmpty()
                if (startForegroundTracking(techId = techId, techName = techName)) START_STICKY else START_NOT_STICKY
            }
            else -> START_NOT_STICKY
        }
    }

    private fun startForegroundTracking(techId: String, techName: String): Boolean {
        val hasLocation =
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasLocation) {
            Log.w(TAG, "Cannot start location foreground service without location permission.")
            stopSelf()
            return false
        }

        val resolvedTechId = resolveImmutableTechDocId(techId, techName)
        val sharingEnabled = _trackingState.value.isLocationSharingEnabled
        val startNotification = buildNotification(
            if (sharingEnabled) "Sharing live GPS route with Dispatch..." else "Local GPS odometer active (Sharing paused)"
        )
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, startNotification, fgType)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start location foreground service: ${e.message}")
            stopSelf()
            return false
        }

        _trackingState.value = _trackingState.value.copy(
            isTracking = true,
            technicianId = resolvedTechId,
            technicianName = techName,
            cloudSharingStatus = if (sharingEnabled) GpsCloudSharingStatus.LIVE_SHARED else GpsCloudSharingStatus.LOCAL_ONLY,
            startTimeMillis = if (_trackingState.value.startTimeMillis == 0L) System.currentTimeMillis() else _trackingState.value.startTimeMillis
        )

        requestLocationUpdates()
        return true
    }

    private fun requestLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Location permissions missing for route tracking")
            return
        }

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateIntervalMillis(3000L)
            .setMinUpdateDistanceMeters(8f)
            .setWaitForAccurateLocation(true)
            .build()

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException requesting location updates: ${e.message}")
        }
    }

    private fun onNewLocation(location: Location) {
        if (!location.latitude.isFinite() || !location.longitude.isFinite()) return
        val current = _trackingState.value
        val nowMillis = System.currentTimeMillis()
        val speedMph = (location.speed * 2.23694f).coerceAtLeast(0f)

        var distanceAddedMiles = 0.0
        val prev = lastLocation
        if (prev != null) {
            val meters = prev.distanceTo(location)
            // Filter noise: only count valid movements between 5m and 1000m (to skip GPS teleports)
            if (meters in 5.0..1000.0) {
                distanceAddedMiles = (meters / 1609.344)
            }
        }
        lastLocation = location

        val newWaypoint = GpsWaypoint(
            latitude = location.latitude,
            longitude = location.longitude,
            timestamp = nowMillis,
            speedMph = speedMph,
            accuracyMeters = location.accuracy
        )

        val updatedMiles = current.totalDistanceMiles + distanceAddedMiles
        val boundedWaypoints = pruneWaypoints(
            waypoints = current.waypoints + newWaypoint,
            nowMillis = nowMillis,
            maxWaypoints = current.maxRetainedWaypoints,
            retentionWindowMinutes = current.retentionWindowMinutes
        )

        _trackingState.value = current.copy(
            currentLat = location.latitude,
            currentLng = location.longitude,
            currentSpeedMph = speedMph,
            totalDistanceMiles = updatedMiles,
            waypoints = boundedWaypoints,
            totalWaypointsRecorded = current.totalWaypointsRecorded + 1,
            lastUpdatedMillis = nowMillis
        )

        val shareTag = if (current.isLocationSharingEnabled) "Live Shared" else "Local Only"
        updateNotification(
            "$shareTag • %.1f mi (%d/%d pts)".format(
                Locale.US,
                updatedMiles,
                boundedWaypoints.size,
                current.maxRetainedWaypoints
            )
        )

        // Sync real-time location to Firestore for Admin/Dispatch view
        syncLocationToCloud(location, updatedMiles, speedMph)
    }

    private fun shouldThrottleCloudSync(loc: Location, nowMillis: Long): Boolean {
        if (lastCloudSyncMillis == 0L || lastCloudSyncLocation == null) return false
        val elapsedMs = nowMillis - lastCloudSyncMillis
        val movedMeters = lastCloudSyncLocation?.distanceTo(loc) ?: Float.MAX_VALUE
        return elapsedMs < MIN_CLOUD_SYNC_INTERVAL_MS && movedMeters < MIN_CLOUD_SYNC_DISTANCE_METERS
    }

    private fun syncLocationToCloud(
        loc: Location,
        totalMiles: Double,
        speedMph: Float,
        force: Boolean = false
    ) {
        val stateSnap = _trackingState.value
        if (!stateSnap.isLocationSharingEnabled) {
            _trackingState.value = stateSnap.copy(
                cloudSharingStatus = GpsCloudSharingStatus.LOCAL_ONLY,
                pendingUploadRetries = 0
            )
            return
        }

        val nowMillis = System.currentTimeMillis()
        if (!force && shouldThrottleCloudSync(loc, nowMillis)) return

        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (uid.isNullOrBlank()) {
            _trackingState.value = stateSnap.copy(
                cloudSharingStatus = GpsCloudSharingStatus.LOCAL_ONLY
            )
            return
        }

        // Always keep latest fix queued in case an upload is currently in flight or fails
        pendingRetryLocation = Location(loc)
        pendingRetryMiles = totalMiles
        pendingRetrySpeedMph = speedMph

        if (!isCloudUploadInFlight.compareAndSet(false, true)) {
            return
        }

        serviceScope.launch {
            try {
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                val current = _trackingState.value
                val techName = current.technicianName.trim().take(120).ifBlank { "Field Technician" }
                val immutableTechDocId = resolveImmutableTechDocId(current.technicianId, techName)
                val uploadMillis = System.currentTimeMillis()

                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "technicianId" to immutableTechDocId,
                    "technicianName" to techName,
                    "latitude" to loc.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to loc.longitude.coerceIn(-180.0, 180.0),
                    "speedMph" to speedMph.toDouble().coerceIn(0.0, 150.0),
                    "totalMilesDrivenToday" to totalMiles.coerceIn(0.0, 2000.0),
                    "lastUpdatedTimestamp" to uploadMillis,
                    "isTrackingActive" to true
                )

                db.collection("users")
                    .document(uid)
                    .collection("tech_live_locations")
                    .document(immutableTechDocId)
                    .set(payload)
                    .await()

                // Update throttle timestamps ONLY after Firestore confirms the write succeeded
                lastCloudSyncMillis = uploadMillis
                lastCloudSyncLocation = Location(loc)
                retryUploadJob?.cancel()
                retryUploadJob = null

                _trackingState.value = _trackingState.value.copy(
                    cloudSharingStatus = GpsCloudSharingStatus.LIVE_SHARED,
                    lastSuccessfulCloudSyncMillis = uploadMillis,
                    pendingUploadRetries = 0
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val nextRetries = (_trackingState.value.pendingUploadRetries + 1).coerceAtMost(20)
                _trackingState.value = _trackingState.value.copy(
                    cloudSharingStatus = GpsCloudSharingStatus.RETRY_QUEUED,
                    pendingUploadRetries = nextRetries
                )
                Log.w(TAG, "Live location cloud upload failed (retry #$nextRetries queued): ${e.message}")
                scheduleCloudUploadRetry(nextRetries)
            } finally {
                isCloudUploadInFlight.set(false)
            }
        }
    }

    private fun scheduleCloudUploadRetry(attempt: Int) {
        retryUploadJob?.cancel()
        retryUploadJob = serviceScope.launch {
            val backoffMs = (3_000L * (1L shl (attempt - 1).coerceIn(0, 3))).coerceAtMost(30_000L)
            delay(backoffMs)
            val current = _trackingState.value
            val retryLoc = pendingRetryLocation
            if (current.isTracking && current.isLocationSharingEnabled && retryLoc != null) {
                syncLocationToCloud(
                    loc = retryLoc,
                    totalMiles = pendingRetryMiles,
                    speedMph = pendingRetrySpeedMph,
                    force = true
                )
            }
        }
    }

    private fun stopTracking() {
        retryUploadJob?.cancel()
        retryUploadJob = null
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing location updates: ${e.message}")
        }

        val current = _trackingState.value
        _trackingState.value = current.copy(
            isTracking = false,
            cloudSharingStatus = GpsCloudSharingStatus.OFF,
            pendingUploadRetries = 0
        )
        lastCloudSyncMillis = 0L
        lastCloudSyncLocation = null

        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (!uid.isNullOrBlank()) {
            serviceScope.launch {
                try {
                    val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                    val techName = current.technicianName.trim().take(120).ifBlank { "Field Technician" }
                    val immutableTechDocId = resolveImmutableTechDocId(current.technicianId, techName)
                    val stopPayload = hashMapOf<String, Any>(
                        "userId" to uid,
                        "technicianId" to immutableTechDocId,
                        "technicianName" to techName,
                        "latitude" to current.currentLat.coerceIn(-90.0, 90.0),
                        "longitude" to current.currentLng.coerceIn(-180.0, 180.0),
                        "speedMph" to 0.0,
                        "totalMilesDrivenToday" to current.totalDistanceMiles.coerceIn(0.0, 2000.0),
                        "isTrackingActive" to false,
                        "lastUpdatedTimestamp" to System.currentTimeMillis()
                    )
                    db.collection("users")
                        .document(uid)
                        .collection("tech_live_locations")
                        .document(immutableTechDocId)
                        .set(stopPayload)
                        .await()
                } catch (e: Exception) {
                    Log.w(TAG, "Live location stop sync skipped: ${e.message}")
                }
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Technician GPS Route Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background GPS recording and mileage odometer for pool service routes"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(subText: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RouteTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Rainbow Pools Route Tracking Active")
            .setContentText(subText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop Route", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "RouteTrackingService foreground timeout reached; stopping tracking cleanly.")
        stopTracking()
        stopSelf(startId)
    }

    override fun onDestroy() {
        stopTracking()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "rainbow_route_tracking_channel"
        const val NOTIFICATION_ID = 2024
        const val TAG = "RouteTrackingService"
        private const val MIN_CLOUD_SYNC_INTERVAL_MS = 15_000L
        private const val MIN_CLOUD_SYNC_DISTANCE_METERS = 50f

        const val ACTION_START = "com.example.service.action.START_TRACKING"
        const val ACTION_STOP = "com.example.service.action.STOP_TRACKING"
        const val EXTRA_TECH_NAME = "extra_tech_name"
        const val EXTRA_TECH_ID = "extra_tech_id"

        private val _trackingState = MutableStateFlow(RouteTrackingState())
        val trackingState: StateFlow<RouteTrackingState> = _trackingState.asStateFlow()

        /**
         * Resolves an immutable Firestore document ID for a technician's live GPS stream.
         * Prefers the immutable technician ID (`tech_1`, `tech_2`, UUID) over sanitized names
         * so two technicians with identical names never overwrite one another's live location.
         */
        fun resolveImmutableTechDocId(technicianId: String, technicianName: String): String {
            val cleanId = technicianId.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(100)
            if (cleanId.isNotBlank()) return cleanId

            val cleanName = technicianName.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_\\-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(80)
                .ifBlank { "field_technician" }
            val nameHash = (technicianName.trim().hashCode() and 0x7FFFFFFF) % 10000
            return "tech_${cleanName}_$nameHash"
        }

        /**
         * Enforces bounded in-memory waypoint retention by pruning points older than
         * [retentionWindowMinutes] and capping list size to [maxWaypoints].
         */
        fun pruneWaypoints(
            waypoints: List<GpsWaypoint>,
            nowMillis: Long = System.currentTimeMillis(),
            maxWaypoints: Int = WaypointRetentionPreset.STANDARD.maxWaypoints,
            retentionWindowMinutes: Int = WaypointRetentionPreset.STANDARD.retentionWindowMinutes
        ): List<GpsWaypoint> {
            if (waypoints.isEmpty()) return emptyList()
            val safeMax = maxWaypoints.coerceIn(10, 5_000)
            val safeWindowMs = retentionWindowMinutes.coerceIn(5, 1_440) * 60_000L
            val cutoffMillis = nowMillis - safeWindowMs
            val timeFiltered = waypoints.filter { it.timestamp >= cutoffMillis }
            return if (timeFiltered.size > safeMax) {
                timeFiltered.takeLast(safeMax)
            } else {
                timeFiltered
            }
        }

        fun setRetentionPolicy(
            maxWaypoints: Int,
            retentionWindowMinutes: Int
        ) {
            val current = _trackingState.value
            val safeMax = maxWaypoints.coerceIn(50, 5_000)
            val safeMins = retentionWindowMinutes.coerceIn(15, 1_440)
            _trackingState.value = current.copy(
                maxRetainedWaypoints = safeMax,
                retentionWindowMinutes = safeMins,
                waypoints = pruneWaypoints(
                    waypoints = current.waypoints,
                    nowMillis = System.currentTimeMillis(),
                    maxWaypoints = safeMax,
                    retentionWindowMinutes = safeMins
                )
            )
        }

        fun setRetentionPreset(preset: WaypointRetentionPreset) {
            setRetentionPolicy(preset.maxWaypoints, preset.retentionWindowMinutes)
        }

        fun setLocationSharingEnabled(enabled: Boolean) {
            val current = _trackingState.value
            val nextStatus = when {
                !current.isTracking -> GpsCloudSharingStatus.OFF
                enabled -> GpsCloudSharingStatus.LIVE_SHARED
                else -> GpsCloudSharingStatus.LOCAL_ONLY
            }
            _trackingState.value = current.copy(
                isLocationSharingEnabled = enabled,
                cloudSharingStatus = nextStatus,
                pendingUploadRetries = if (enabled) current.pendingUploadRetries else 0
            )
        }

        fun startTracking(
            context: Context,
            technicianName: String = "Robert Offenbacker",
            technicianId: String = ""
        ) {
            val resolvedId = resolveImmutableTechDocId(technicianId, technicianName)
            _trackingState.value = _trackingState.value.copy(
                technicianId = resolvedId,
                technicianName = technicianName
            )
            val intent = Intent(context, RouteTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TECH_NAME, technicianName)
                putExtra(EXTRA_TECH_ID, resolvedId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopTracking(context: Context) {
            val intent = Intent(context, RouteTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun resetMileage() {
            _trackingState.value = _trackingState.value.copy(
                totalDistanceMiles = 0.0,
                waypoints = emptyList(),
                totalWaypointsRecorded = 0,
                startTimeMillis = if (_trackingState.value.isTracking) System.currentTimeMillis() else 0L
            )
        }
    }
}
