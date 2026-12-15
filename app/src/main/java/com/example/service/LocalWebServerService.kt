package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PoolApplication
import com.example.util.LocalWebServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.net.Inet4Address

/**
 * Persistent Foreground Service (dataSync) keeping the built-in local Wi-Fi Admin Portal HTTP/HTTPS server
 * alive in the background while continuously tracking live Wi-Fi network state via ConnectivityManager.
 *
 * When Wi-Fi disconnects (e.g., switching to 5G/LTE), the notification and server state immediately
 * transition to "Standby (No Wi-Fi)" instead of displaying a stale LAN IP address.
 */
class LocalWebServerService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var stateCollectorJob: Job? = null
    private var stopRequestedByAction = false
    private var connectivityManager: ConnectivityManager? = null
    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerWifiNetworkCallback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRequestedByAction = true
                runCatching { (application as PoolApplication).localWebAdminServer.stop() }
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                stopRequestedByAction = false
                val app = application as PoolApplication
                // Refresh Wi-Fi state synchronously BEFORE building the initial foreground notification
                // so a stale IP is never shown when Wi-Fi is off.
                val liveInitialState = runCatching {
                    app.localWebAdminServer.updateWifiNetworkState()
                }.getOrElse { app.localWebAdminServer.state.value }

                val notification = buildNotification(liveInitialState)
                val startedForeground = runCatching {
                    val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
                }.isSuccess

                if (!startedForeground) {
                    isServiceActive = false
                    Log.w(TAG, "Unable to enter foreground for LocalWebServerService; starting sockets in-process and stopping service cleanly.")
                    Thread({
                        runCatching {
                            app.localWebAdminServer.start()
                            app.localWebAdminServer.updateWifiNetworkState()
                        }
                    }, "RainbowPools-WebAdmin-Fallback").apply {
                        isDaemon = true
                        start()
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                isServiceActive = true

                // Ensure a single state collector job is active
                stateCollectorJob?.cancel()
                stateCollectorJob = serviceScope.launch {
                    app.localWebAdminServer.state.collectLatest { state ->
                        if (state.isRunning) {
                            updateNotification(state)
                        }
                    }
                }

                serviceScope.launch(Dispatchers.IO) {
                    runCatching {
                        app.localWebAdminServer.start()
                        app.localWebAdminServer.updateWifiNetworkState()
                    }.onFailure {
                        Log.e(TAG, "Failed to start local web admin server: ${it.message}", it)
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isServiceActive = false
        Log.w(TAG, "LocalWebServerService dataSync timeout reached; stopping foreground cleanly.")
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf(startId)
    }

    override fun onDestroy() {
        isServiceActive = false
        unregisterWifiNetworkCallback()
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        serviceScope.cancel()
        if (stopRequestedByAction) {
            runCatching { (application as? PoolApplication)?.localWebAdminServer?.stop() }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerWifiNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshServerWifiStatus(cm, network)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val ipv4s = linkProperties.linkAddresses
                    .mapNotNull { it.address }
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    .mapNotNull { it.hostAddress?.takeIf(String::isNotBlank) }
                    .distinct()
                serviceScope.launch(Dispatchers.IO) {
                    val server = (application as? PoolApplication)?.localWebAdminServer ?: return@launch
                    if (ipv4s.isNotEmpty()) {
                        server.updateWifiNetworkState(wifiConnectedOverride = true, wifiIpsOverride = ipv4s)
                    } else {
                        server.updateWifiNetworkState()
                    }
                }
            }

            override fun onLost(network: Network) {
                serviceScope.launch(Dispatchers.IO) {
                    val server = (application as? PoolApplication)?.localWebAdminServer ?: return@launch
                    // Re-check remaining Wi-Fi/Ethernet networks; if none remain, immediately enter Standby
                    server.updateWifiNetworkState()
                }
            }

            override fun onUnavailable() {
                serviceScope.launch(Dispatchers.IO) {
                    val server = (application as? PoolApplication)?.localWebAdminServer ?: return@launch
                    server.updateWifiNetworkState(wifiConnectedOverride = false, wifiIpsOverride = emptyList())
                }
            }
        }
        wifiNetworkCallback = callback
        runCatching {
            cm.registerNetworkCallback(request, callback)
        }.onFailure {
            Log.w(TAG, "Unable to register Wi-Fi NetworkCallback: ${it.message}")
            wifiNetworkCallback = null
        }
    }

    private fun refreshServerWifiStatus(cm: ConnectivityManager, network: Network) {
        val linkProps = runCatching { cm.getLinkProperties(network) }.getOrNull()
        val ipv4s = linkProps?.linkAddresses
            ?.mapNotNull { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.mapNotNull { it.hostAddress?.takeIf(String::isNotBlank) }
            ?.distinct()
            .orEmpty()
        serviceScope.launch(Dispatchers.IO) {
            val server = (application as? PoolApplication)?.localWebAdminServer ?: return@launch
            if (ipv4s.isNotEmpty()) {
                server.updateWifiNetworkState(wifiConnectedOverride = true, wifiIpsOverride = ipv4s)
            } else {
                server.updateWifiNetworkState()
            }
        }
    }

    private fun unregisterWifiNetworkCallback() {
        val cm = connectivityManager
        val cb = wifiNetworkCallback
        if (cm != null && cb != null) {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        wifiNetworkCallback = null
        connectivityManager = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Wi-Fi Admin Background Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live Wi-Fi status for the local Rainbow Pools desktop & phone admin server"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: LocalWebServerState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, LocalWebServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val (title, subtitle) = formatNotificationCopy(state)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop Server", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(state: LocalWebServerState) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching {
            manager?.notify(NOTIFICATION_ID, buildNotification(state))
        }
    }

    companion object {
        private const val TAG = "LocalWebServerService"
        @Volatile
        var isServiceActive: Boolean = false
            private set
        const val CHANNEL_ID = "rainbow_wifi_server_channel"
        const val NOTIFICATION_ID = 2026
        const val ACTION_START = "com.example.service.action.START_WIFI_SERVER"
        const val ACTION_STOP = "com.example.service.action.STOP_WIFI_SERVER"

        internal fun formatNotificationCopy(state: LocalWebServerState): Pair<String, String> {
            if (!state.isRunning) {
                return "Rainbow Pools Wi-Fi Server" to "Starting local admin server…"
            }
            if (!state.isWifiConnected || state.activeWifiIp.isBlank()) {
                return "Wi-Fi Server Standby • No Wi-Fi" to
                    "Paused while on cellular/offline. Reconnect to Wi-Fi to resume local LAN portal."
            }
            val urlText = state.preferredUrl
            val subtitle = when {
                urlText.startsWith("https://") -> "LIVE on Wi-Fi • Encrypted HTTPS at $urlText • SSL + Token active"
                urlText.startsWith("http://") -> "LIVE on Wi-Fi • Admin Portal at $urlText"
                else -> "LIVE on Wi-Fi (${state.activeWifiIp})"
            }
            return "Rainbow Pools Wi-Fi Server • LIVE" to subtitle
        }

        fun startServer(context: Context) {
            runCatching {
                val intent = Intent(context, LocalWebServerService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stopServer(context: Context) {
            runCatching {
                val intent = Intent(context, LocalWebServerService::class.java).apply {
                    action = ACTION_STOP
                }
                // Deliver ACTION_STOP cleanly if running, and fall back to stopService
                context.startService(intent)
            }.onFailure {
                runCatching {
                    context.stopService(Intent(context, LocalWebServerService::class.java))
                }
            }
        }
    }
}
