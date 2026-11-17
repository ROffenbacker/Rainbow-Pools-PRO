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
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class GpsWaypoint(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val speedMph: Float = 0f,
    val accuracyMeters: Float = 0f
)

data class RouteTrackingState(
    val isTracking: Boolean = false,
    val technicianName: String = "Robert Offenbacker",
    val currentLat: Double = 27.9897,
    val currentLng: Double = -82.2789,
    val currentSpeedMph: Float = 0f,
    val totalDistanceMiles: Double = 0.0,
    val startTimeMillis: Long = 0L,
    val waypoints: List<GpsWaypoint> = emptyList(),
    val lastUpdatedMillis: Long = 0L
) {
    val durationMinutes: Long
        get() = if (startTimeMillis > 0L) (System.currentTimeMillis() - startTimeMillis) / 60000L else 0L
}

/**
 * Foreground Service for background technician route recording and real-time GPS tracking.
 * Records waypoints, calculates total driven mileage, and streams location to Dispatch.
 */
class RouteTrackingService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private var lastLocation: Location? = null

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
        when (action) {
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
            }
            ACTION_START -> {
                val techName = intent?.getStringExtra(EXTRA_TECH_NAME) ?: "Robert Offenbacker"
                startForegroundTracking(techName)
            }
        }
        return START_STICKY
    }

    private fun startForegroundTracking(techName: String) {
        val hasLocation =
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasLocation) {
            Log.w(TAG, "Cannot start location foreground service without location permission.")
            stopSelf()
            return
        }

        val startNotification = buildNotification("Starting GPS route tracking...")
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, startNotification, fgType)
        } catch (se: SecurityException) {
            Log.e(TAG, "Foreground location permission missing: ${se.message}")
            stopSelf()
            return
        }

        _trackingState.value = _trackingState.value.copy(
            isTracking = true,
            technicianName = techName,
            startTimeMillis = if (_trackingState.value.startTimeMillis == 0L) System.currentTimeMillis() else _trackingState.value.startTimeMillis
        )

        requestLocationUpdates()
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
        val current = _trackingState.value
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
            timestamp = System.currentTimeMillis(),
            speedMph = speedMph,
            accuracyMeters = location.accuracy
        )

        val updatedMiles = current.totalDistanceMiles + distanceAddedMiles
        val updatedWaypoints = current.waypoints + newWaypoint

        _trackingState.value = current.copy(
            currentLat = location.latitude,
            currentLng = location.longitude,
            currentSpeedMph = speedMph,
            totalDistanceMiles = updatedMiles,
            waypoints = updatedWaypoints,
            lastUpdatedMillis = System.currentTimeMillis()
        )

        updateNotification(
            "Tracking Route • %.1f mi (%d stops/points)".format(Locale.US, updatedMiles, updatedWaypoints.size)
        )

        // Sync real-time location to Firestore for Admin/Dispatch view
        syncLocationToCloud(location, updatedMiles, speedMph)
    }

    private fun syncLocationToCloud(loc: Location, totalMiles: Double, speedMph: Float) {
        serviceScope.launch {
            try {
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                val techDoc = _trackingState.value.technicianName.replace(" ", "_").lowercase(Locale.US)
                val payload = hashMapOf<String, Any>(
                    "technicianName" to _trackingState.value.technicianName,
                    "latitude" to loc.latitude,
                    "longitude" to loc.longitude,
                    "speedMph" to speedMph,
                    "totalMilesDrivenToday" to totalMiles,
                    "lastUpdatedTimestamp" to System.currentTimeMillis(),
                    "isTrackingActive" to true
                )
                db.collection("tech_live_locations").document(techDoc).set(payload)
            } catch (e: Exception) {
                // Ignore cloud sync network errors during offline driving
            }
        }
    }

    private fun stopTracking() {
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing location updates: ${e.message}")
        }

        val current = _trackingState.value
        _trackingState.value = current.copy(isTracking = false)

        serviceScope.launch {
            try {
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                val techDoc = current.technicianName.replace(" ", "_").lowercase(Locale.US)
                db.collection("tech_live_locations").document(techDoc)
                    .update("isTrackingActive", false, "lastUpdatedTimestamp", System.currentTimeMillis())
            } catch (e: Exception) {
                // ignore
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

        const val ACTION_START = "com.example.service.action.START_TRACKING"
        const val ACTION_STOP = "com.example.service.action.STOP_TRACKING"
        const val EXTRA_TECH_NAME = "extra_tech_name"

        private val _trackingState = MutableStateFlow(RouteTrackingState())
        val trackingState: StateFlow<RouteTrackingState> = _trackingState.asStateFlow()

        fun startTracking(context: Context, technicianName: String = "Robert Offenbacker") {
            val intent = Intent(context, RouteTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TECH_NAME, technicianName)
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
                startTimeMillis = if (_trackingState.value.isTracking) System.currentTimeMillis() else 0L
            )
        }
    }
}
