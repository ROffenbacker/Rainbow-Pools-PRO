package com.example.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.local.PoolDatabase
import com.example.data.repository.PoolRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

data class LocalWebServerState(
    val isRunning: Boolean = false,
    val isWifiConnected: Boolean = false,
    val activeWifiIp: String = "",
    val networkStatusLabel: String = "Stopped",
    val url: String = "",
    val port: Int = 8765,
    val httpsUrl: String = "",
    val httpsPort: Int = 0,
    val sslEnabled: Boolean = false,
    val certFingerprintSha256: String = "",
    val rootCaFingerprintSha256: String = "",
    val securityToken: String = "",
    val tokenMasked: String = "",
    val requireTokenOnLan: Boolean = true,
    val serverStartedAtMs: Long = 0L,
    val totalRequestsServed: Long = 0L,
    val lastSyncTimestamp: Long? = null,
    val lastSyncMessage: String = "",
    val errorMessage: String? = null
) {
    val isLiveOnWifi: Boolean
        get() = isRunning && isWifiConnected && activeWifiIp.isNotBlank()

    val preferredUrl: String
        get() = when {
            !isRunning -> ""
            isWifiConnected && sslEnabled && httpsUrl.isNotBlank() -> httpsUrl
            isWifiConnected && url.isNotBlank() -> url
            else -> ""
        }

    fun buildTokenizedUrl(useLoopback: Boolean = false): String {
        val base = when {
            sslEnabled && httpsPort > 0 && useLoopback -> "https://127.0.0.1:$httpsPort"
            isWifiConnected && sslEnabled && httpsUrl.isNotBlank() -> httpsUrl
            useLoopback && port > 0 -> "http://127.0.0.1:$port"
            isWifiConnected && url.isNotBlank() -> url
            else -> ""
        }
        return if (base.isNotBlank() && securityToken.isNotBlank()) {
            "$base/#token=$securityToken"
        } else {
            base
        }
    }
}

/**
 * Lightweight built-in Wi-Fi HTTP + TLS/HTTPS server bundled inside the Android app.
 * Allows any desktop browser on the same Wi-Fi network to open the full
 * Rainbow Pools Desktop Web Admin Portal over encrypted HTTPS with local SSL certificates
 * and cryptographic Bearer security tokens, syncing edits directly to Room.
 */
class LocalWebAdminServer(
    private val context: Context,
    private val database: PoolDatabase,
    private val repository: PoolRepository
) {
    private val TAG = "LocalWebAdminServer"
    private val lock = Any()
    private val syncLock = Any()
    private val sslManager = LocalSslCertificateManager(context)

    private val _state = MutableStateFlow(LocalWebServerState())
    val state: StateFlow<LocalWebServerState> = _state.asStateFlow()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var httpsServerSocket: SSLServerSocket? = null

    @Volatile
    private var activeSslBundle: LocalSslBundle? = null

    @Volatile
    private var running = false

    @Volatile
    var strictLoopbackToken: Boolean = false

    private var acceptThread: Thread? = null
    private var httpsAcceptThread: Thread? = null
    private var workerPool: ExecutorService? = null
    private val requestsServedCounter = AtomicLong(0L)
    @Volatile
    private var serverStartedAtMs: Long = 0L

    // Per-IP failed PIN auth throttle (5 failures -> 30s cooldown, bounded map)
    private data class AuthAttemptState(
        var failures: Int = 0,
        var lockoutUntilMs: Long = 0L,
        var lastSeenMs: Long = System.currentTimeMillis()
    )
    private val authAttempts = ConcurrentHashMap<String, AuthAttemptState>()

    // In-memory pre-compressed static web asset cache (eliminates ~950KB APK reads & shrinks Wi-Fi transfers ~5x)
    private data class CachedWebAsset(
        val rawBytes: ByteArray,
        val gzipBytes: ByteArray,
        val etag: String
    )
    private val webAssetCache = ConcurrentHashMap<String, CachedWebAsset>()

    // Revision-keyed in-memory cache for GET /api/data (avoids redundant Room scans, JSON serialization & gzip on unchanged polls)
    private data class CachedApiSnapshot(
        val versionKey: String,
        val etag: String,
        val rawBytes: ByteArray,
        val gzipBytes: ByteArray
    )
    private val apiSnapshotCache = ConcurrentHashMap<String, CachedApiSnapshot>()

    // Lightweight memoized counters for 5-second /api/status heartbeats (zero JSON parsing when unchanged)
    private data class CachedWoStats(
        val raw: String?,
        val totalCount: Int,
        val openAndScheduledCount: Int,
        val activeWorkCount: Int
    )
    private data class CachedRouteNotesStats(
        val raw: String?,
        val totalCount: Int,
        val activeCount: Int
    )
    @Volatile
    private var cachedWoStats: CachedWoStats? = null
    @Volatile
    private var cachedRouteNotesStats: CachedRouteNotesStats? = null

    // Scoped in-memory session tokens for non-admin Field Technicians (never granted the Admin SSL token)
    private data class FieldTechSession(
        val token: String,
        val technicianId: String,
        val technicianName: String,
        val tenantId: String,
        val role: String = com.example.data.model.TenantRole.FIELD_TECHNICIAN.name,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private data class VerifiedOperator(
        val operatorName: String,
        val isAdmin: Boolean,
        val technicianId: String = "",
        val roleLabel: String = if (isAdmin) "Admin / Manager" else "Field Technician"
    )

    private val fieldTechSessions = ConcurrentHashMap<String, FieldTechSession>()
    private val secureRandom = SecureRandom()

    fun areSocketsHealthy(): Boolean {
        synchronized(lock) {
            if (!running) return false
            val httpOk = serverSocket != null && serverSocket?.isClosed == false
            if (!httpOk) return false
            val current = _state.value
            val httpsOk = !current.sslEnabled || (httpsServerSocket != null && httpsServerSocket?.isClosed == false)
            return httpsOk
        }
    }

    private fun bindHttpServerSocket(preferredPort: Int): Pair<ServerSocket, Int> {
        val wildcard = InetAddress.getByName("0.0.0.0")
        for (candidate in preferredPort..(preferredPort + 15)) {
            val s = ServerSocket()
            try {
                s.reuseAddress = true
                s.bind(InetSocketAddress(wildcard, candidate), 32)
                return s to candidate
            } catch (_: Exception) {
                runCatching { s.close() }
            }
        }
        val fallback = ServerSocket()
        fallback.reuseAddress = true
        fallback.bind(InetSocketAddress(wildcard, 0), 32)
        return fallback to fallback.localPort
    }

    private fun bindHttpsServerSocket(sslBundle: LocalSslBundle, preferredPort: Int): Pair<SSLServerSocket, Int>? {
        val sslFactory = sslBundle.sslContext.serverSocketFactory
        val wildcard = InetAddress.getByName("0.0.0.0")
        for (candidate in preferredPort..(preferredPort + 15)) {
            val s = runCatching { sslFactory.createServerSocket() as SSLServerSocket }.getOrNull() ?: continue
            try {
                s.reuseAddress = true
                configureTlsProtocols(s)
                s.bind(InetSocketAddress(wildcard, candidate), 32)
                return s to candidate
            } catch (_: Exception) {
                runCatching { s.close() }
            }
        }
        return runCatching {
            val s = sslFactory.createServerSocket() as SSLServerSocket
            s.reuseAddress = true
            configureTlsProtocols(s)
            s.bind(InetSocketAddress(wildcard, 0), 32)
            s to s.localPort
        }.getOrNull()
    }

    fun start(preferredPort: Int = 8765): LocalWebServerState {
        synchronized(lock) {
            if (running && serverSocket != null && serverSocket?.isClosed == false) {
                val current = _state.value
                // If HTTP is healthy but the HTTPS listener died or was closed, cleanly rebind it now
                if (current.sslEnabled && (httpsServerSocket == null || httpsServerSocket?.isClosed == true)) {
                    val wifiIps = resolveWifiIpv4Addresses()
                    val certSansIps = wifiIps.ifEmpty { listOf("127.0.0.1") }
                    runCatching {
                        val bundle = activeSslBundle ?: sslManager.getOrCreateSslBundle(certSansIps)
                        val targetHttpsPort = if (current.httpsPort > 0) current.httpsPort else (current.port + 1)
                        val rebound = bindHttpsServerSocket(bundle, targetHttpsPort)
                        if (rebound != null) {
                            activeSslBundle = bundle
                            httpsServerSocket = rebound.first
                            startHttpsAcceptLoop(rebound.first)
                            val updatedHttpsUrl = if (current.isWifiConnected && current.activeWifiIp.isNotBlank()) {
                                "https://${current.activeWifiIp}:${rebound.second}"
                            } else {
                                ""
                            }
                            _state.value = current.copy(
                                httpsPort = rebound.second,
                                httpsUrl = updatedHttpsUrl,
                                sslEnabled = true
                            )
                            Log.i(TAG, "Recovered Local HTTPS listener on port ${rebound.second}")
                        }
                    }.onFailure { e ->
                        Log.w(TAG, "Could not recover Local HTTPS listener: ${e.message}")
                    }
                }
                return _state.value
            }

            val (boundSocket, chosenPort) = try {
                bindHttpServerSocket(preferredPort)
            } catch (e: Exception) {
                val failed = LocalWebServerState(
                    isRunning = false,
                    errorMessage = "Could not start local server: ${e.message}"
                )
                _state.value = failed
                return failed
            }

            val wifiIps = resolveWifiIpv4Addresses()
            val wifiConnected = wifiIps.isNotEmpty()
            val ip = wifiIps.firstOrNull().orEmpty()
            val certSansIps = wifiIps.ifEmpty { listOf("127.0.0.1") }
            val apiToken = sslManager.getOrCreateSecurityToken()
            val requireTokenLan = sslManager.isTokenRequiredOnLan()

            // Start native TLS/HTTPS listener on chosenPort + 1 (e.g. 8766) with SO_REUSEADDR
            var boundHttpsSocket: SSLServerSocket? = null
            var chosenHttpsPort = 0
            var sslBundle: LocalSslBundle? = null
            try {
                sslBundle = sslManager.getOrCreateSslBundle(certSansIps)
                val boundHttps = bindHttpsServerSocket(sslBundle, chosenPort + 1)
                if (boundHttps != null) {
                    boundHttpsSocket = boundHttps.first
                    chosenHttpsPort = boundHttps.second
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Local HTTPS listener unavailable, running HTTP only: ${e.message}")
                boundHttpsSocket = null
                chosenHttpsPort = 0
            }

            serverSocket = boundSocket
            httpsServerSocket = boundHttpsSocket
            activeSslBundle = sslBundle
            running = true
            serverStartedAtMs = System.currentTimeMillis()
            requestsServedCounter.set(0L)
            workerPool = ThreadPoolExecutor(
                4,
                24,
                60L,
                TimeUnit.SECONDS,
                LinkedBlockingQueue(128)
            ) { runnable ->
                Thread(runnable, "RainbowPools-WebAdmin-Worker").apply { isDaemon = true }
            }.apply {
                allowCoreThreadTimeOut(true)
            }

            val liveHttpUrl = if (wifiConnected) "http://$ip:$chosenPort" else "http://127.0.0.1:$chosenPort"
            val sslActive = boundHttpsSocket != null && chosenHttpsPort > 0
            val liveHttpsUrl = if (wifiConnected && sslActive) "https://$ip:$chosenHttpsPort" else ""
            val displayPrimary = if (sslActive && liveHttpsUrl.isNotBlank()) liveHttpsUrl else liveHttpUrl
            val statusLabel = if (wifiConnected) "LIVE on Wi-Fi ($ip)" else "Standby • Waiting for Wi-Fi"
            _state.value = LocalWebServerState(
                isRunning = true,
                isWifiConnected = wifiConnected,
                activeWifiIp = ip,
                networkStatusLabel = statusLabel,
                url = liveHttpUrl,
                port = chosenPort,
                httpsUrl = liveHttpsUrl,
                httpsPort = chosenHttpsPort,
                sslEnabled = sslActive,
                certFingerprintSha256 = sslBundle?.leafFingerprintSha256.orEmpty(),
                rootCaFingerprintSha256 = sslBundle?.rootCaFingerprintSha256.orEmpty(),
                securityToken = apiToken,
                tokenMasked = LocalSslCertificateManager.maskToken(apiToken),
                requireTokenOnLan = requireTokenLan,
                serverStartedAtMs = serverStartedAtMs,
                totalRequestsServed = 0L,
                lastSyncTimestamp = _state.value.lastSyncTimestamp,
                lastSyncMessage = when {
                    !wifiConnected -> "Standby (No Wi-Fi). Server will auto-publish when you reconnect to Wi-Fi."
                    sslActive -> "Encrypted HTTPS live ($displayPrimary) with Local SSL + Security Token."
                    else -> "Ready on Wi-Fi ($liveHttpUrl). Open this address on your computer."
                },
                errorMessage = null
            )

            acceptThread = Thread({
                while (running && serverSocket === boundSocket && !boundSocket.isClosed) {
                    try {
                        val socket = boundSocket.accept()
                        try {
                            workerPool?.execute { handleClient(socket, isTls = false) } ?: runCatching { socket.close() }
                        } catch (_: Throwable) {
                            runCatching { socket.close() }
                        }
                    } catch (_: Exception) {
                        if (running && serverSocket === boundSocket && !boundSocket.isClosed) {
                            Log.d(TAG, "HTTP accept loop interrupted.")
                        }
                    }
                }
            }, "RainbowPools-WebAdmin-Accept-HTTP").apply {
                isDaemon = true
                start()
            }

            if (boundHttpsSocket != null) {
                startHttpsAcceptLoop(boundHttpsSocket)
            }

            // Pre-warm gzipped static web assets in background so first LAN load is instant (<50ms)
            workerPool?.execute {
                runCatching {
                    getCachedWebAsset("webadmin/index.html")
                    getCachedWebAsset("webadmin/sw.js")
                    getCachedWebAsset("webadmin/leaflet.css")
                    getCachedWebAsset("webadmin/leaflet.js")
                }
            }

            Log.i(TAG, "Started LocalWebAdminServer wifi=$wifiConnected HTTP=$liveHttpUrl HTTPS=$liveHttpsUrl")
            return _state.value
        }
    }

    private fun startHttpsAcceptLoop(tlsServer: SSLServerSocket) {
        httpsAcceptThread = Thread({
            while (running && httpsServerSocket === tlsServer && !tlsServer.isClosed) {
                try {
                    val socket = tlsServer.accept()
                    try {
                        workerPool?.execute { handleClient(socket, isTls = true) } ?: runCatching { socket.close() }
                    } catch (_: Throwable) {
                        runCatching { socket.close() }
                    }
                } catch (_: Exception) {
                    if (running && httpsServerSocket === tlsServer && !tlsServer.isClosed) {
                        Log.d(TAG, "HTTPS accept loop interrupted.")
                    }
                }
            }
        }, "RainbowPools-WebAdmin-Accept-HTTPS").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Live Wi-Fi network state updater invoked by LocalWebServerService's ConnectivityManager.NetworkCallback
     * (and testable directly with explicit overrides).
     * Immediately drops stale LAN URLs when Wi-Fi disconnects and auto-refreshes URLs + SSL SANs on reconnect.
     */
    fun updateWifiNetworkState(
        wifiConnectedOverride: Boolean? = null,
        wifiIpsOverride: List<String>? = null
    ): LocalWebServerState {
        synchronized(lock) {
            val current = _state.value
            val resolvedIps = wifiIpsOverride ?: resolveWifiIpv4Addresses()
            val isWifiNow = wifiConnectedOverride ?: resolvedIps.isNotEmpty()
            val activeIp = if (isWifiNow) resolvedIps.firstOrNull().orEmpty() else ""
            val actuallyLiveWifi = isWifiNow && activeIp.isNotBlank()

            if (!running || !current.isRunning) {
                val updatedStopped = current.copy(
                    isWifiConnected = actuallyLiveWifi,
                    activeWifiIp = activeIp,
                    networkStatusLabel = if (actuallyLiveWifi) "Stopped (Wi-Fi ready)" else "Stopped (No Wi-Fi)"
                )
                _state.value = updatedStopped
                return updatedStopped
            }

            // If a new Wi-Fi IP appeared that isn't covered in our TLS leaf cert SANs, OR if HTTPS socket died, rebind cleanly with SO_REUSEADDR
            var effectiveHttpsPort = current.httpsPort
            var effectiveSslEnabled = current.sslEnabled
            if (actuallyLiveWifi && (current.sslEnabled || current.httpsPort > 0)) {
                val covered = activeSslBundle?.coveredIps.orEmpty()
                val httpsDead = httpsServerSocket == null || httpsServerSocket?.isClosed == true
                if (activeIp !in covered || httpsDead) {
                    runCatching {
                        val refreshedBundle = sslManager.getOrCreateSslBundle(resolvedIps.ifEmpty { listOf(activeIp) })
                        val oldHttps = httpsServerSocket
                        val targetPort = if (current.httpsPort > 0) current.httpsPort else (current.port + 1)
                        runCatching { oldHttps?.close() }
                        val rebound = bindHttpsServerSocket(refreshedBundle, targetPort)
                        if (rebound != null) {
                            activeSslBundle = refreshedBundle
                            httpsServerSocket = rebound.first
                            effectiveHttpsPort = rebound.second
                            effectiveSslEnabled = true
                            startHttpsAcceptLoop(rebound.first)
                            Log.i(TAG, "Refreshed Local HTTPS listener SANs for Wi-Fi IP $activeIp on port ${rebound.second}")
                        } else {
                            httpsServerSocket = null
                            effectiveHttpsPort = 0
                            effectiveSslEnabled = false
                            Log.w(TAG, "Could not rebind Local HTTPS listener after closing old socket; falling back to HTTP.")
                        }
                    }.onFailure { e ->
                        if (httpsServerSocket?.isClosed != false) {
                            httpsServerSocket = null
                            effectiveHttpsPort = 0
                            effectiveSslEnabled = false
                        }
                        Log.w(TAG, "Could not live-rebind HTTPS socket for new IP $activeIp: ${e.message}")
                    }
                }
            }

            val nextHttpUrl = when {
                actuallyLiveWifi && current.port > 0 -> "http://$activeIp:${current.port}"
                current.port > 0 -> "http://127.0.0.1:${current.port}"
                else -> ""
            }
            val nextHttpsUrl = if (actuallyLiveWifi && effectiveSslEnabled && effectiveHttpsPort > 0) "https://$activeIp:$effectiveHttpsPort" else ""
            val nextLabel = if (actuallyLiveWifi) {
                "LIVE on Wi-Fi ($activeIp)"
            } else {
                "Standby • Waiting for Wi-Fi"
            }
            val nextMsg = when {
                !actuallyLiveWifi -> "Standby (No Wi-Fi). Paused LAN portal while on cellular/offline."
                nextHttpsUrl.isNotBlank() -> "Encrypted HTTPS live ($nextHttpsUrl) on Wi-Fi."
                else -> "Wi-Fi Server live ($nextHttpUrl)."
            }
            val updated = current.copy(
                isWifiConnected = actuallyLiveWifi,
                activeWifiIp = activeIp,
                networkStatusLabel = nextLabel,
                url = nextHttpUrl,
                httpsUrl = nextHttpsUrl,
                httpsPort = effectiveHttpsPort,
                sslEnabled = effectiveSslEnabled,
                certFingerprintSha256 = activeSslBundle?.leafFingerprintSha256 ?: current.certFingerprintSha256,
                rootCaFingerprintSha256 = activeSslBundle?.rootCaFingerprintSha256 ?: current.rootCaFingerprintSha256,
                totalRequestsServed = requestsServedCounter.get(),
                lastSyncMessage = nextMsg
            )
            _state.value = updated
            return updated
        }
    }

    fun stop() {
        synchronized(lock) {
            running = false
            runCatching { serverSocket?.close() }
            runCatching { httpsServerSocket?.close() }
            serverSocket = null
            httpsServerSocket = null
            workerPool?.shutdownNow()
            workerPool = null
            acceptThread = null
            httpsAcceptThread = null
            fieldTechSessions.clear()
            apiSnapshotCache.clear()
            serverStartedAtMs = 0L
            _state.value = _state.value.copy(
                isRunning = false,
                isWifiConnected = false,
                activeWifiIp = "",
                networkStatusLabel = "Stopped",
                url = "",
                httpsUrl = "",
                httpsPort = 0,
                sslEnabled = false,
                serverStartedAtMs = 0L,
                errorMessage = null
            )
            Log.i(TAG, "Stopped LocalWebAdminServer")
        }
    }

    fun rotateSecurityToken(): String {
        val next = sslManager.rotateSecurityToken()
        fieldTechSessions.clear()
        _state.value = _state.value.copy(
            securityToken = next,
            tokenMasked = LocalSslCertificateManager.maskToken(next),
            lastSyncMessage = "Rotated Local SSL Security Token (${LocalSslCertificateManager.maskToken(next)})."
        )
        return next
    }

    fun setRequireTokenOnLan(required: Boolean) {
        sslManager.setTokenRequiredOnLan(required)
        _state.value = _state.value.copy(
            requireTokenOnLan = required,
            lastSyncMessage = if (required) {
                "LAN API Security Token enforcement enabled."
            } else {
                "LAN API Security Token relaxed (HTTPS still active)."
            }
        )
    }

    fun regenerateSslCertificates(): LocalWebServerState {
        val wasRunning = running
        val portBefore = _state.value.port.takeIf { it > 0 } ?: 8765
        if (wasRunning) stop()
        sslManager.regenerateCertificates(resolveAllLocalIpv4Addresses())
        return if (wasRunning) {
            start(portBefore)
        } else {
            _state.value
        }
    }

    fun shareRootCaCertificate() {
        LocalSslCertificateManager.shareRootCaCertificate(context, resolveAllLocalIpv4Addresses())
    }

    private fun configureTlsProtocols(sslServerSocket: SSLServerSocket) {
        val preferred = listOf("TLSv1.3", "TLSv1.2").filter { it in sslServerSocket.supportedProtocols }
        if (preferred.isNotEmpty()) {
            sslServerSocket.enabledProtocols = preferred.toTypedArray()
        }
    }

    private fun handleClient(socket: Socket, isTls: Boolean = false) {
        try {
            socket.soTimeout = 12_000
            runCatching { socket.tcpNoDelay = true }
            if (isTls && socket is SSLSocket) {
                socket.startHandshake()
            }
            requestsServedCounter.incrementAndGet()
            val output = socket.getOutputStream()

            val remoteAddr = socket.inetAddress
            if (remoteAddr != null && !isAllowedLocalNetworkAddress(remoteAddr)) {
                Log.w(TAG, "Blocked non-LAN connection from ${remoteAddr.hostAddress}")
                sendJson(output, 403, JSONObject().put("error", "Local Wi-Fi network access only"))
                return
            }

            val input = BufferedInputStream(socket.getInputStream())
            val headerBytes = readUntilHeaderEnd(input) ?: return
            val headerText = String(headerBytes, StandardCharsets.US_ASCII)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestParts = lines[0].trim().split(" ")
            if (requestParts.size < 2) return
            val method = requestParts[0].uppercase()
            val fullRequestTarget = requestParts[1]
            val rawPath = fullRequestTarget.substringBefore("?")
            val queryParams: Map<String, String> = if ("?" in fullRequestTarget) {
                fullRequestTarget.substringAfter("?")
                    .split("&")
                    .mapNotNull { pair ->
                        val eq = pair.indexOf('=')
                        if (eq <= 0) null
                        else {
                            val k = runCatching { java.net.URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault(pair.substring(0, eq))
                            val v = runCatching { java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault(pair.substring(eq + 1))
                            k to v
                        }
                    }
                    .toMap()
            } else emptyMap()

            var contentLength = 0
            var rawContentLength: Long? = null
            var hostHeader: String? = null
            var originHeader: String? = null
            var secFetchSite: String? = null
            var authHeader: String? = null
            var localTokenHeader: String? = null
            var acceptEncodingHeader: String? = null
            var ifNoneMatchHeader: String? = null
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    when (key) {
                        "content-length" -> {
                            rawContentLength = value.toLongOrNull()
                            contentLength = value.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                        }
                        "host" -> hostHeader = value
                        "origin" -> originHeader = value
                        "sec-fetch-site" -> secFetchSite = value.lowercase()
                        "authorization" -> authHeader = value
                        "x-rp-local-token" -> localTokenHeader = value
                        "accept-encoding" -> acceptEncodingHeader = value.lowercase()
                        "if-none-match" -> ifNoneMatchHeader = value.trim()
                    }
                }
            }
            val acceptsGzip = acceptEncodingHeader?.contains("gzip") == true

            val providedToken = extractSecurityToken(authHeader, localTokenHeader)
            val isAdminToken = providedToken != null && sslManager.isValidSecurityToken(providedToken)
            val fieldSession = if (!isAdminToken) getValidFieldTechSession(providedToken) else null
            val tokenValid = isAdminToken || fieldSession != null
            val isLoopback = remoteAddr?.isLoopbackAddress == true
            val callerIsAdmin = when {
                isAdminToken -> true
                fieldSession != null -> false
                providedToken == null && isLoopback && !strictLoopbackToken -> true
                else -> false
            }

            if (rawContentLength != null && rawContentLength > MAX_BODY_BYTES) {
                sendJson(output, 413, JSONObject().put("error", "Request payload too large"))
                return
            }

            val allowedCorsOrigin = validateBrowserOrigin(originHeader, hostHeader, secFetchSite)
            val isCrossOriginBlocked = isCrossOriginRequest(originHeader, hostHeader, secFetchSite)

            if (method == "OPTIONS") {
                if (isCrossOriginBlocked) {
                    sendJson(output, 403, JSONObject().put("error", "Cross-origin requests are not allowed"))
                } else {
                    sendResponse(
                        output = output,
                        status = 204,
                        reason = "No Content",
                        contentType = "text/plain; charset=utf-8",
                        body = ByteArray(0),
                        allowedOrigin = allowedCorsOrigin,
                        isTls = isTls
                    )
                }
                return
            }

            if (rawPath.startsWith("/api/") && isCrossOriginBlocked) {
                Log.w(TAG, "Blocked cross-origin API request to $rawPath from origin=$originHeader secFetchSite=$secFetchSite")
                sendJson(
                    output = output,
                    status = 403,
                    obj = JSONObject().put("error", "Cross-origin API access denied"),
                    allowedOrigin = null,
                    isTls = isTls
                )
                return
            }

            // Enforce Local Security Token on protected API endpoints
            val isProtectedApi = rawPath == "/api/data" ||
                rawPath == "/api/send-bulk-email" ||
                rawPath == "/api/test-email" ||
                rawPath == "/api/email-prefs" ||
                rawPath == "/api/notify-tech" ||
                rawPath == "/api/ssl/rotate-token" ||
                rawPath == "/api/ssl/config" ||
                rawPath == "/api/cloud/sync-now" ||
                rawPath == "/api/hosted-deploy-bundle.zip" ||
                rawPath == "/api/billing" ||
                rawPath == "/api/settings" ||
                rawPath == "/api/export" ||
                rawPath == "/api/technicians" ||
                rawPath == "/api/maps/autocomplete" ||
                rawPath == "/api/maps/geocode" ||
                rawPath == "/api/product-image" ||
                rawPath == "/api/sms-status" ||
                rawPath == "/api/send-sms" ||
                rawPath == "/api/open-google-messages" ||
                rawPath == "/api/photo" ||
                rawPath == "/api/report-photo" ||
                rawPath.startsWith("/photos/") ||
                rawPath.startsWith("/api/chat/") ||
                rawPath.startsWith("/api/tech/academy/") ||
                rawPath.startsWith("/api/admin/") ||
                (method == "DELETE")
            if (isProtectedApi && !isAuthorizedForProtectedApi(remoteAddr, providedToken, tokenValid)) {
                sendJson(
                    output = output,
                    status = 401,
                    obj = JSONObject()
                        .put("ok", false)
                        .put("authRequired", true)
                        .put("error", "Local SSL Security Token required. Unlock with your Admin/Manager or Technician PIN."),
                    allowedOrigin = allowedCorsOrigin,
                    isTls = isTls
                )
                return
            }

            // Enforce Admin/Manager-only API endpoints (Field Tech tokens receive 403 Forbidden)
            val isAdminOnlyApi = rawPath == "/api/send-bulk-email" ||
                rawPath == "/api/test-email" ||
                rawPath == "/api/email-prefs" ||
                rawPath == "/api/notify-tech" ||
                rawPath == "/api/ssl/rotate-token" ||
                rawPath == "/api/ssl/config" ||
                rawPath == "/api/cloud/sync-now" ||
                rawPath == "/api/hosted-deploy-bundle.zip" ||
                rawPath == "/api/billing" ||
                rawPath == "/api/settings" ||
                rawPath == "/api/export" ||
                rawPath == "/api/technicians" ||
                rawPath.startsWith("/api/admin/") ||
                (method == "DELETE")
            if (isAdminOnlyApi && !callerIsAdmin) {
                Log.w(TAG, "Blocked Field Technician (${fieldSession?.technicianName ?: "unknown"}) from Admin-only endpoint $method $rawPath")
                sendJson(
                    output = output,
                    status = 403,
                    obj = JSONObject()
                        .put("ok", false)
                        .put("adminRequired", true)
                        .put("error", "Admin or Manager access required for this action."),
                    allowedOrigin = allowedCorsOrigin,
                    isTls = isTls
                )
                return
            }

            when {
                method == "GET" && (rawPath == "/" || rawPath == "/index.html") -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/index.html",
                        contentType = "text/html; charset=utf-8",
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf("Cache-Control" to "no-cache"),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls,
                        missingJsonError = "Web admin bundle missing"
                    )
                }

                method == "GET" && rawPath == "/sw.js" -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/sw.js",
                        contentType = "application/javascript; charset=utf-8",
                        allowedOrigin = null,
                        extraHeaders = mapOf(
                            "Service-Worker-Allowed" to "/",
                            "Cache-Control" to "no-cache"
                        ),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/icon.svg" -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/icon.svg",
                        contentType = "image/svg+xml; charset=utf-8",
                        allowedOrigin = null,
                        extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/manifest.webmanifest" -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/manifest.webmanifest",
                        contentType = "application/manifest+json; charset=utf-8",
                        allowedOrigin = null,
                        extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/leaflet.css" -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/leaflet.css",
                        contentType = "text/css; charset=utf-8",
                        allowedOrigin = null,
                        extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/leaflet.js" -> {
                    serveCachedWebAsset(
                        output = output,
                        assetPath = "webadmin/leaflet.js",
                        contentType = "application/javascript; charset=utf-8",
                        allowedOrigin = null,
                        extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                        acceptsGzip = acceptsGzip,
                        ifNoneMatch = ifNoneMatchHeader,
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/api/health" -> {
                    val currentSt = _state.value
                    val uptimeSec = if (serverStartedAtMs > 0L) ((System.currentTimeMillis() - serverStartedAtMs) / 1000L).coerceAtLeast(0L) else 0L
                    val healthJson = JSONObject().apply {
                        put("ok", true)
                        put("status", if (currentSt.isWifiConnected) "live" else "standby_no_wifi")
                        put("wifiConnected", currentSt.isWifiConnected)
                        put("activeWifiIp", currentSt.activeWifiIp)
                        put("networkStatusLabel", currentSt.networkStatusLabel)
                        put("uptimeSec", uptimeSec)
                        put("requestsServed", requestsServedCounter.get())
                        put("revision", BackupManager.getRevision(context))
                        put("hostedReady", true)
                        put("timestamp", System.currentTimeMillis())
                    }
                    sendJson(output, 200, healthJson, allowedCorsOrigin, isTls)
                }

                method == "GET" && (rawPath == "/api/photo" || rawPath.startsWith("/photos/")) -> {
                    val requestedRef = queryParams["id"].orEmpty().trim()
                        .ifBlank { queryParams["uri"].orEmpty().trim() }
                        .ifBlank { rawPath.removePrefix("/photos/").trim() }
                    val lowerRef = requestedRef.lowercase()
                    val isBlockedSchemeOrTraversal = requestedRef.isEmpty() ||
                        requestedRef.length > 120 ||
                        lowerRef.contains("://") ||
                        lowerRef.startsWith("content:") ||
                        lowerRef.startsWith("file:") ||
                        lowerRef.startsWith("data:") ||
                        requestedRef.contains("..") ||
                        requestedRef.contains("/") ||
                        requestedRef.contains("\\") ||
                        lowerRef.contains("%2f") ||
                        lowerRef.contains("%5c") ||
                        lowerRef.contains("%2e") ||
                        !Regex("^[A-Za-z0-9._-]+\\.(jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE).matches(requestedRef)

                    if (isBlockedSchemeOrTraversal) {
                        sendJson(
                            output = output,
                            status = 400,
                            obj = JSONObject().put("ok", false).put("error", "Invalid photo reference. Only approved opaque photo filenames are permitted."),
                            allowedOrigin = allowedCorsOrigin,
                            isTls = isTls
                        )
                        return
                    }

                    val approvedRoots = listOf(
                        File(context.filesDir, "photos/equipment").canonicalFile,
                        File(context.filesDir, "photos").canonicalFile,
                        File(context.filesDir, "pool_photos").canonicalFile
                    )
                    val maxPhotoBytes = 10 * 1024 * 1024
                    val resolvedFile: File? = approvedRoots.firstNotNullOfOrNull { root ->
                        val candidate = runCatching { File(root, requestedRef).canonicalFile }.getOrNull()
                            ?: return@firstNotNullOfOrNull null
                        val withinRoot = candidate.path.startsWith(root.path + File.separator)
                        if (withinRoot && candidate.isFile && candidate.canRead() && candidate.length() in 1..maxPhotoBytes) {
                            candidate
                        } else null
                    }

                    val photoBytes = resolvedFile?.let { f -> runCatching { f.readBytes() }.getOrNull() }
                    if (resolvedFile != null && photoBytes != null && photoBytes.isNotEmpty()) {
                        val contentType = when (resolvedFile.extension.lowercase()) {
                            "png" -> "image/png"
                            "webp" -> "image/webp"
                            else -> "image/jpeg"
                        }
                        sendResponse(
                            output = output,
                            status = 200,
                            reason = "OK",
                            contentType = contentType,
                            body = photoBytes,
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = mapOf(
                                "Cache-Control" to "private, no-store, max-age=0",
                                "Pragma" to "no-cache"
                            ),
                            isTls = isTls
                        )
                    } else {
                        sendJson(output, 404, JSONObject().put("ok", false).put("error", "Photo not found"), allowedCorsOrigin, isTls)
                    }
                }

                method == "GET" && rawPath == "/api/report-photo" -> {
                    val reportId = queryParams["reportId"].orEmpty().trim()
                        .ifBlank { queryParams["id"].orEmpty().trim() }
                    if (reportId.isEmpty() || reportId.length > 160) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Missing or invalid reportId"), allowedCorsOrigin, isTls)
                        return
                    }
                    val report = runBlocking { database.serviceReportDao().getReportById(reportId) }
                    if (report == null) {
                        sendJson(output, 404, JSONObject().put("ok", false).put("error", "Report not found"), allowedCorsOrigin, isTls)
                        return
                    }
                    if (!callerIsAdmin && fieldSession != null) {
                        val sameTech = report.technicianName.equals(fieldSession.technicianName, ignoreCase = true)
                        val assignedCust = if (!sameTech) {
                            runBlocking {
                                val cust = database.customerDao().getAllCustomersDirect().firstOrNull { it.id == report.customerId }
                                cust != null && (
                                    (cust.assignedTechnicianId.isNotBlank() && cust.assignedTechnicianId == fieldSession.technicianId) ||
                                    cust.assignedTechnician.equals(fieldSession.technicianName, ignoreCase = true)
                                )
                            }
                        } else false
                        if (!sameTech && !assignedCust) {
                            sendJson(output, 403, JSONObject().put("ok", false).put("error", "Forbidden for this technician"), allowedCorsOrigin, isTls)
                            return
                        }
                    }
                    val jpegBytes = ReportShareHelper.getPhotoJpegBytes(context, report.photoUri, maxWidth = 840, quality = 82)
                    if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                        sendResponse(
                            output = output,
                            status = 200,
                            reason = "OK",
                            contentType = "image/jpeg",
                            body = jpegBytes,
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = mapOf(
                                "Cache-Control" to "private, max-age=3600"
                            ),
                            isTls = isTls
                        )
                    } else {
                        sendJson(output, 404, JSONObject().put("ok", false).put("error", "No readable photo attached to this report"), allowedCorsOrigin, isTls)
                    }
                }

                method == "GET" && rawPath == "/api/maps/autocomplete" -> {
                    val q = queryParams["q"].orEmpty().trim()
                    val biasLat = queryParams["lat"]?.toDoubleOrNull() ?: AddressAutocompleteService.DEFAULT_BIAS_LAT
                    val biasLon = queryParams["lon"]?.toDoubleOrNull() ?: AddressAutocompleteService.DEFAULT_BIAS_LON
                    val suggestions = if (q.length >= 3) {
                        runBlocking { AddressAutocompleteService.suggestAddresses(q, biasLat, biasLon, 6) }
                    } else emptyList()
                    val arr = org.json.JSONArray()
                    suggestions.forEach { s ->
                        arr.put(
                            JSONObject()
                                .put("description", s.description)
                                .put("primaryText", s.primaryText)
                                .put("secondaryText", s.secondaryText)
                                .put("placeId", s.placeId)
                                .put("magicKey", s.magicKey)
                                .put("source", s.source)
                        )
                    }
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("googleConfigured", RouteEtaService.resolveMapsApiKey().isNotBlank())
                            .put("suggestions", arr),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "GET" && rawPath == "/api/maps/geocode" -> {
                    val q = queryParams["q"].orEmpty().trim()
                    val placeId = queryParams["placeId"].orEmpty().trim()
                    val magicKey = queryParams["magicKey"].orEmpty().trim()
                    val source = queryParams["source"].orEmpty().trim()
                    val bypass = queryParams["fresh"] == "1"
                    val hit = runBlocking {
                        when {
                            placeId.isNotBlank() -> AddressAutocompleteService.fetchGooglePlaceDetails(placeId)
                                ?: if (q.isNotBlank()) AddressAutocompleteService.geocodeAddress(q, context, bypass) else null
                            magicKey.isNotBlank() && q.isNotBlank() -> AddressAutocompleteService.resolveSuggestion(
                                AddressSuggestion(
                                    description = q,
                                    primaryText = q,
                                    secondaryText = "",
                                    magicKey = magicKey,
                                    source = source.ifBlank { "arcgis" }
                                ),
                                context
                            )
                            q.isNotBlank() -> AddressAutocompleteService.geocodeAddress(q, context, bypass)
                            else -> null
                        }
                    }
                    val respObj = JSONObject().put("ok", hit != null)
                    if (hit != null) {
                        respObj.put(
                            "hit",
                            JSONObject()
                                .put("lat", hit.latitude)
                                .put("lon", hit.longitude)
                                .put("formattedAddress", hit.formattedAddress)
                                .put("source", hit.source)
                        )
                    }
                    sendJson(output, 200, respObj, allowedCorsOrigin, isTls)
                }

                method == "GET" && rawPath == "/api/product-image" -> {
                    val name = queryParams["q"].orEmpty().trim()
                    val category = queryParams["category"].orEmpty().trim()
                    val force = queryParams["fresh"] == "1"
                    val imageUrl = if (name.isNotBlank()) {
                        runBlocking {
                            ChemicalProductImageResolver.resolveProductImageUrl(
                                context = context,
                                name = name,
                                category = category,
                                forceRefresh = force
                            )
                        }
                    } else null
                    val fallbackUrl = if (name.isNotBlank()) {
                        ChemicalProductImageResolver.getCuratedFallbackUrl(name, category)
                    } else null
                    val respObj = JSONObject()
                        .put("ok", !imageUrl.isNullOrBlank())
                        .put("imageUrl", imageUrl.orEmpty())
                        .put("fallbackUrl", fallbackUrl.orEmpty())
                        .put("query", ChemicalProductImageResolver.buildSearchQuery(name, category))
                    sendJson(output, 200, respObj, allowedCorsOrigin, isTls)
                }

                method == "GET" && rawPath == "/api/hosted-deploy-bundle.zip" -> {
                    val zipBytes = buildHostedDeployZipBytes(context)
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "application/zip",
                        body = zipBytes,
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"rainbow-pools-hosted-site.zip\""
                        ),
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/api/status" -> {
                    val emailMeta = runCatching { EmailCredentialsStore(context).loadStatusMetadata() }.getOrNull()
                    val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                    val woStats = resolveWorkOrderStatusStats(companyPrefs.getString("desktop_work_orders", null))
                    val woUpdatedAt = companyPrefs.getLong("desktop_work_orders_updated_at", 0L)
                    val routeNotesStats = resolveRouteNotesStatusStats(companyPrefs.getString("desktop_route_notes", null))
                    val routeNotesUpdatedAt = companyPrefs.getLong("desktop_route_notes_updated_at", 0L)
                    val currentSt = _state.value
                    val bundle = activeSslBundle
                    val uptimeSec = if (serverStartedAtMs > 0L) ((System.currentTimeMillis() - serverStartedAtMs) / 1000L).coerceAtLeast(0L) else 0L
                    val fbUser = runCatching {
                        if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                        } else null
                    }.getOrNull()
                    val syncSnapshot = repository.syncInfo.value
                    val autoCloudSyncEnabled = companyPrefs.getBoolean("auto_cloud_sync_on_change", true)
                    val (cloudInvCount, cloudInvAt) = repository.getLastObservedCloudInvoicesTelemetry()
                    val cloudChemCount = repository.getLastObservedCloudChemicalsCount()
                    val (suppressedInv, suppressedChem) = repository.getLastSuppressedCloudCounts()
                    val pendingDeletesPreview = if (callerIsAdmin) repository.getPendingDeletesSummary(5) else emptyList()
                    val pendingDeletesCount = if (callerIsAdmin) BackupManager.getPendingCloudDeletes(context).size else 0
                    val entityCounts = if (callerIsAdmin) {
                        runCatching {
                            runBlocking {
                                val activeInvoices = database.invoiceDao().getAllInvoicesDirect().count { inv ->
                                    !SyncTimestampPolicy.isDeletedByTombstone(
                                        BackupManager.getDeletedTimestamp(context, "invoices", inv.id),
                                        inv.lastModified
                                    )
                                }
                                mapOf<String, Any>(
                                    "customersCount" to database.customerDao().getAllCustomersDirect().size,
                                    "bodiesOfWaterCount" to database.bodyOfWaterDao().getAllBodiesDirect().size,
                                    "poolEquipmentCount" to database.poolEquipmentDao().getAllEquipmentDirect().size,
                                    "chemicalsCount" to database.chemicalDao().getAllChemicalsList().size,
                                    "lastCloudChemicalsCount" to (cloudChemCount ?: -1),
                                    "invoicesCount" to activeInvoices,
                                    "cloudConfirmedInvoicesCount" to repository.countConfirmedLocalInvoices(fbUser?.uid),
                                    "lastCloudInvoicesCount" to (cloudInvCount ?: -1),
                                    "lastCloudInvoicesAt" to cloudInvAt,
                                    "suppressedInvoicesCount" to suppressedInv,
                                    "suppressedChemicalsCount" to suppressedChem,
                                    "phonePendingDeletesCount" to pendingDeletesCount,
                                    "phonePendingDeletesPreview" to org.json.JSONArray(pendingDeletesPreview),
                                    "reportsCount" to database.serviceReportDao().getAllReportsDirect().size,
                                    "techsCount" to database.technicianDao().getAllTechniciansDirect().size,
                                    "routeStopsCount" to database.routeStopDao().getAllStopsDirect().size
                                )
                            }
                        }.getOrDefault(emptyMap())
                    } else emptyMap()
                    val statusJson = JSONObject().apply {
                        put("ok", true)
                        put("mode", "android-local-wifi")
                        put("appName", "Rainbow Pools")
                        put("wifiConnected", currentSt.isWifiConnected)
                        put("activeWifiIp", currentSt.activeWifiIp)
                        put("networkStatusLabel", currentSt.networkStatusLabel)
                        put("uptimeSec", uptimeSec)
                        put("requestsServed", requestsServedCounter.get())
                        put("hostedReady", true)
                        put("port", currentSt.port)
                        put("httpUrl", currentSt.url)
                        put("httpsEnabled", currentSt.sslEnabled)
                        put("httpsPort", currentSt.httpsPort)
                        put("httpsUrl", currentSt.httpsUrl)
                        put("isHttps", isTls)
                        put("certFingerprintSha256", currentSt.certFingerprintSha256)
                        put("rootCaFingerprintSha256", currentSt.rootCaFingerprintSha256)
                        put("coveredIps", org.json.JSONArray(bundle?.coveredIps ?: listOf("127.0.0.1")))
                        put("certExpiresAt", bundle?.expiresAtMs ?: 0L)
                        put("tokenRequired", sslManager.isTokenRequiredOnLan() && (strictLoopbackToken || remoteAddr?.isLoopbackAddress != true))
                        put("tokenRequiredOnLan", sslManager.isTokenRequiredOnLan())
                        put("tokenVerified", tokenValid)
                        put("isAdmin", callerIsAdmin)
                        put("operator", fieldSession?.technicianName ?: "")
                        put("technicianId", fieldSession?.technicianId ?: "")
                        put("role", if (callerIsAdmin) "Admin / Manager" else "Field Technician")
                        put("tokenMasked", if (callerIsAdmin) currentSt.tokenMasked else "")
                        put("phoneCloudSignedIn", fbUser != null)
                        put("phoneCloudEmail", if (callerIsAdmin) (fbUser?.email ?: "") else "")
                        put("phoneCloudUid", if (callerIsAdmin) (fbUser?.uid ?: "") else "")
                        put("phoneLastCloudSyncAt", syncSnapshot.lastSyncTimestamp)
                        put("phonePendingSyncCount", syncSnapshot.pendingCount)
                        put("phoneIsSyncing", syncSnapshot.isSyncing)
                        put("phoneCloudOnline", syncSnapshot.isOnline)
                        put("phoneCloudMessage", syncSnapshot.message)
                        put("autoCloudSyncEnabled", autoCloudSyncEnabled)
                        put("revision", BackupManager.getRevision(context))
                        put("workOrdersCount", woStats.totalCount)
                        put("workOrdersOpenCount", woStats.openAndScheduledCount)
                        put("workOrdersActiveCount", woStats.activeWorkCount)
                        put("workOrdersUpdatedAt", woUpdatedAt)
                        put("routeNotesCount", routeNotesStats.totalCount)
                        put("routeNotesActiveCount", routeNotesStats.activeCount)
                        put("routeNotesUpdatedAt", routeNotesUpdatedAt)
                        entityCounts.forEach { (k, v) -> put(k, v) }
                        put("directEmailReady", if (callerIsAdmin) emailMeta?.isConfiguredForDirectSend == true else false)
                        put("directSendEnabled", if (callerIsAdmin) emailMeta?.directSendEnabled == true else false)
                        put("allowAdminEmailInBulk", if (callerIsAdmin) emailMeta?.allowAdminEmailInBulk == true else false)
                        put("hasAppPassword", if (callerIsAdmin) emailMeta?.hasAppPassword == true else false)
                        put("senderEmail", if (callerIsAdmin) (emailMeta?.senderEmail ?: "") else "")
                        put("senderName", emailMeta?.senderName ?: "Rainbow Pools Unlimited LLC")
                        put("smtpHost", if (callerIsAdmin) (emailMeta?.smtpHost ?: "smtp.gmail.com") else "")
                        put("smtpPort", if (callerIsAdmin) (emailMeta?.smtpPort ?: 465) else 0)
                        put("useSsl", emailMeta?.useSsl ?: true)
                        put("providerPreset", if (callerIsAdmin) (emailMeta?.providerPreset?.name ?: "GMAIL") else "")
                        put("timestamp", System.currentTimeMillis())
                    }
                    sendJson(output, 200, statusJson, allowedCorsOrigin, isTls)
                }

                method == "GET" && (rawPath == "/api/ssl/root-ca.crt" || rawPath == "/rainbowpools-local-ca.crt") -> {
                    val pemBytes = activeSslBundle?.rootCaPemBytes
                        ?: sslManager.getRootCaPemBytes(resolveAllLocalIpv4Addresses())
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "application/x-x509-ca-cert",
                        body = pemBytes,
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"RainbowPools-Local-CA.crt\""
                        ),
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/api/ssl/install-ubuntu.sh" -> {
                    val pemText = String(
                        activeSslBundle?.rootCaPemBytes ?: sslManager.getRootCaPemBytes(resolveAllLocalIpv4Addresses()),
                        StandardCharsets.US_ASCII
                    )
                    val script = LocalSslCertificateManager.buildUbuntuTrustScript(
                        rootCaPem = pemText,
                        httpsUrl = _state.value.httpsUrl.ifBlank { "https://127.0.0.1:${_state.value.httpsPort}" }
                    )
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "text/x-shellscript; charset=utf-8",
                        body = script.toByteArray(StandardCharsets.UTF_8),
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"install-rainbowpools-ssl-ubuntu.sh\""
                        ),
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/api/ssl/install-windows.cmd" -> {
                    val pemText = String(
                        activeSslBundle?.rootCaPemBytes ?: sslManager.getRootCaPemBytes(resolveAllLocalIpv4Addresses()),
                        StandardCharsets.US_ASCII
                    )
                    val script = LocalSslCertificateManager.buildWindowsTrustScript(
                        rootCaPem = pemText,
                        httpsUrl = _state.value.httpsUrl.ifBlank { "https://127.0.0.1:${_state.value.httpsPort}" }
                    )
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "application/octet-stream",
                        body = script.toByteArray(StandardCharsets.UTF_8),
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"install-rainbowpools-ssl-windows.cmd\""
                        ),
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/api/ssl/install-mac.command" -> {
                    val pemText = String(
                        activeSslBundle?.rootCaPemBytes ?: sslManager.getRootCaPemBytes(resolveAllLocalIpv4Addresses()),
                        StandardCharsets.US_ASCII
                    )
                    val script = LocalSslCertificateManager.buildMacTrustScript(
                        rootCaPem = pemText,
                        httpsUrl = _state.value.httpsUrl.ifBlank { "https://127.0.0.1:${_state.value.httpsPort}" }
                    )
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "text/x-shellscript; charset=utf-8",
                        body = script.toByteArray(StandardCharsets.UTF_8),
                        allowedOrigin = allowedCorsOrigin,
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"install-rainbowpools-ssl-mac.command\""
                        ),
                        isTls = isTls
                    )
                }

                method == "GET" && rawPath == "/ssl-setup" -> {
                    val currentSt = _state.value
                    val httpUrl = currentSt.url.ifBlank { "http://127.0.0.1:${currentSt.port}" }
                    val httpsUrl = currentSt.httpsUrl.ifBlank { "https://127.0.0.1:${currentSt.httpsPort}" }
                    val safeHttpsUrl = escapeHtml(httpsUrl)
                    val safeUbuntuCmd = escapeHtml("curl -fsSL $httpUrl/api/ssl/install-ubuntu.sh | bash")
                    val html = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Rainbow Pools — Trust Local HTTPS Certificate</title>
<style>
  body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#0b172a;color:#e2e8f0;margin:0;padding:24px;}
  .wrap{max-width:740px;margin:0 auto;background:#111f38;border:1px solid #243b61;border-radius:16px;padding:24px;box-shadow:0 20px 50px rgba(0,0,0,.35);}
  h1{margin:0 0 8px;font-size:22px;color:#38bdf8;}
  p,li{color:#cbd5e1;line-height:1.6;font-size:14px;}
  pre{background:#091122;border:1px solid #1e3a5f;border-radius:10px;padding:12px 14px;overflow-x:auto;color:#7dd3fc;font-size:13px;}
  .btns{display:flex;flex-wrap:wrap;gap:10px;margin:14px 0;}
  a.btn{display:inline-block;padding:10px 15px;border-radius:10px;font-weight:700;text-decoration:none;font-size:13px;background:#0284c7;color:#fff;}
  a.btn.alt{background:#1e293b;border:1px solid #334155;color:#e2e8f0;}
  a.btn.green{background:#059669;}
  .box{background:#0f1d35;border:1px solid #1e3a5f;border-radius:12px;padding:14px;margin-top:14px;}
</style></head><body><div class="wrap">
  <h1>Fix Chrome &ldquo;Not Secure&rdquo; Warning (1-Time Trust Setup)</h1>
  <p>Google Chrome marks private Wi-Fi HTTPS servers as &ldquo;Not Secure&rdquo; until your computer trusts your phone's Local Root CA certificate once. Your phone automatically renews server certificates under this same Root CA even if your Wi-Fi IP changes.</p>
  <div class="btns">
    <a class="btn" href="/api/ssl/install-ubuntu.sh" download>Download Ubuntu Installer (.sh)</a>
    <a class="btn alt" href="/api/ssl/root-ca.crt" download>Download Trust Cert (.crt)</a>
    <a class="btn alt" href="/api/ssl/install-windows.cmd" download>Windows (.cmd)</a>
    <a class="btn alt" href="/api/ssl/install-mac.command" download>macOS (.command)</a>
    <a class="btn green" href="$safeHttpsUrl">Open Encrypted HTTPS Portal</a>
  </div>
  <div class="box">
    <strong>Ubuntu Linux — 1-Command Setup for Google Chrome / Chromium / Brave:</strong>
    <pre>$safeUbuntuCmd</pre>
    <p style="margin:6px 0 0;">This installs <code>RainbowPools-Local-CA.crt</code> into Chrome's NSS trust database (<code>~/.pki/nssdb</code>), which Ubuntu Chrome requires. Then close and reopen Chrome and open <strong>$safeHttpsUrl</strong>.</p>
  </div>
  <div class="box">
    <strong>Ubuntu Chrome GUI (No Terminal):</strong>
    <ol style="margin:6px 0 0 18px;padding:0;">
      <li>Click <strong>Download Trust Cert (.crt)</strong> above.</li>
      <li>In Chrome, open <code>chrome://certificate-manager</code> (or <code>chrome://settings/certificates</code> &rarr; <strong>Authorities</strong>).</li>
      <li>Click <strong>Import</strong>, pick <code>RainbowPools-Local-CA.crt</code>, check <strong>Trust this certificate for identifying websites</strong>, and click <strong>OK</strong>.</li>
      <li>Restart Chrome and open <strong>$safeHttpsUrl</strong>.</li>
    </ol>
  </div>
</div></body></html>"""
                    sendResponse(
                        output = output,
                        status = 200,
                        reason = "OK",
                        contentType = "text/html; charset=utf-8",
                        body = html.toByteArray(StandardCharsets.UTF_8),
                        allowedOrigin = allowedCorsOrigin,
                        isTls = isTls
                    )
                }

                method == "POST" && rawPath == "/api/auth/token" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = runCatching {
                        if (bodyBytes.isNotEmpty()) JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val clientKey = remoteAddr?.hostAddress ?: "unknown"
                    val now = System.currentTimeMillis()
                    val attempt = authAttempts.computeIfAbsent(clientKey) { AuthAttemptState() }
                    synchronized(attempt) {
                        if (now < attempt.lockoutUntilMs) {
                            val waitSec = ((attempt.lockoutUntilMs - now + 999L) / 1000L).coerceAtLeast(1L)
                            sendJson(
                                output,
                                429,
                                JSONObject().put("ok", false).put("error", "Too many failed attempts. Wait ${waitSec}s and try again."),
                                allowedCorsOrigin,
                                isTls
                            )
                            return
                        }
                    }

                    val directCandidateToken = reqJson.optString("token", "").trim()
                    if (directCandidateToken.isNotEmpty()) {
                        val existingField = getValidFieldTechSession(directCandidateToken)
                        if (sslManager.isValidSecurityToken(directCandidateToken)) {
                            authAttempts.remove(clientKey)
                            sendJson(
                                output,
                                200,
                                JSONObject()
                                    .put("ok", true)
                                    .put("token", sslManager.getOrCreateSecurityToken())
                                    .put("tokenMasked", LocalSslCertificateManager.maskToken(sslManager.getOrCreateSecurityToken()))
                                    .put("operator", "Token Verified")
                                    .put("role", "Admin / Manager")
                                    .put("technicianId", "")
                                    .put("isAdmin", true),
                                allowedCorsOrigin,
                                isTls
                            )
                        } else if (existingField != null) {
                            authAttempts.remove(clientKey)
                            sendJson(
                                output,
                                200,
                                JSONObject()
                                    .put("ok", true)
                                    .put("token", existingField.token)
                                    .put("tokenMasked", LocalSslCertificateManager.maskToken(existingField.token))
                                    .put("operator", existingField.technicianName)
                                    .put("role", "Field Technician")
                                    .put("technicianId", existingField.technicianId)
                                    .put("isAdmin", false),
                                allowedCorsOrigin,
                                isTls
                            )
                        } else {
                            recordAuthFailure(clientKey)
                            sendJson(
                                output,
                                401,
                                JSONObject().put("ok", false).put("error", "Invalid Local SSL Security Token."),
                                allowedCorsOrigin,
                                isTls
                            )
                        }
                        return
                    }

                    val enteredPin = reqJson.optString("pin", "").trim()
                    val operatorQuery = reqJson.optString("operator", "").trim()
                    val verifyResult = verifyPinOnDevice(operatorQuery, enteredPin)
                    if (verifyResult != null) {
                        authAttempts.remove(clientKey)
                        val issuedToken = if (verifyResult.isAdmin) {
                            sslManager.getOrCreateSecurityToken()
                        } else {
                            createFieldTechSession(
                                technicianId = verifyResult.technicianId,
                                technicianName = verifyResult.operatorName
                            ).token
                        }
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", true)
                                .put("token", issuedToken)
                                .put("tokenMasked", LocalSslCertificateManager.maskToken(issuedToken))
                                .put("operator", verifyResult.operatorName)
                                .put("technicianId", verifyResult.technicianId)
                                .put("role", verifyResult.roleLabel)
                                .put("isAdmin", verifyResult.isAdmin),
                            allowedCorsOrigin,
                            isTls
                        )
                    } else {
                        recordAuthFailure(clientKey)
                        sendJson(
                            output,
                            401,
                            JSONObject().put("ok", false).put("error", "Operator not recognized or incorrect PIN. Select an active Technician, Manager, or Master Admin."),
                            allowedCorsOrigin,
                            isTls
                        )
                    }
                }

                method == "POST" && rawPath == "/api/ssl/rotate-token" -> {
                    val rotated = rotateSecurityToken()
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("token", rotated)
                            .put("tokenMasked", LocalSslCertificateManager.maskToken(rotated)),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/ssl/config" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = runCatching {
                        if (bodyBytes.isNotEmpty()) JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                    if (reqJson.has("tokenRequiredOnLan")) {
                        setRequireTokenOnLan(reqJson.optBoolean("tokenRequiredOnLan", true))
                    }
                    if (reqJson.has("autoCloudSyncEnabled")) {
                        companyPrefs.edit()
                            .putBoolean("auto_cloud_sync_on_change", reqJson.optBoolean("autoCloudSyncEnabled", true))
                            .apply()
                    }
                    if (reqJson.optBoolean("resetStats", false)) {
                        requestsServedCounter.set(0L)
                        _state.value = _state.value.copy(
                            totalRequestsServed = 0L,
                            lastSyncMessage = "Reset local server request counter from desktop portal."
                        )
                    }
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("tokenRequiredOnLan", sslManager.isTokenRequiredOnLan())
                            .put("autoCloudSyncEnabled", companyPrefs.getBoolean("auto_cloud_sync_on_change", true))
                            .put("requestsServed", requestsServedCounter.get()),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/cloud/sync-now" -> {
                    val reqBytes = if (contentLength > 0) readExactBytes(input, contentLength) else ByteArray(0)
                    val reqJson = runCatching {
                        if (reqBytes.isNotEmpty()) JSONObject(String(reqBytes, StandardCharsets.UTF_8)) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val forcePushMissing = reqJson.optBoolean("forcePushMissing", false)
                    val clearTombstones = callerIsAdmin && reqJson.optBoolean("clearTombstones", false)
                    val purgeRemoteOrphans = callerIsAdmin && reqJson.optBoolean("purgeRemoteOrphans", false)
                    val requestedCollections = buildSet {
                        val arr = reqJson.optJSONArray("collections")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                arr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                            }
                        }
                    }
                    val fbUser = runCatching {
                        if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                        } else null
                    }.getOrNull()
                    if (fbUser == null) {
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", false)
                                .put("phoneCloudSignedIn", false)
                                .put("error", "Sign in with Google on your Android phone (Settings → Cloud Sync) to enable 2-way Firebase Cloud sync."),
                            allowedCorsOrigin,
                            isTls
                        )
                    } else {
                        var clearedTombstonesCount = 0
                        var purgedRemoteOrphansCount = 0
                        val (woOk, syncOk) = synchronized(syncLock) {
                            val result = runCatching {
                                runBlocking {
                                    val wo = repository.syncWorkOrdersWithCloudAndLocal()
                                    val main = when {
                                        purgeRemoteOrphans -> {
                                            val (purged, ok) = repository.purgeExtraCloudDocsToMatchLocal(
                                                collections = requestedCollections.ifEmpty { setOf("invoices", "chemicals") }
                                            )
                                            purgedRemoteOrphansCount = purged
                                            ok
                                        }
                                        clearTombstones -> {
                                            val (cleared, ok) = repository.clearLocalTombstonesAndResync(
                                                collections = requestedCollections,
                                                forcePushMissing = forcePushMissing
                                            )
                                            clearedTombstonesCount = cleared
                                            ok
                                        }
                                        else -> repository.syncPendingDataNow(forcePushMissing = forcePushMissing)
                                    }
                                    wo to main
                                }
                            }.getOrElse { false to false }
                            apiSnapshotCache.clear()
                            result
                        }
                        val snap = repository.syncInfo.value
                        val syncedFully = syncOk && snap.pendingCount == 0
                        val confirmedTs = snap.lastSyncTimestamp
                        val (cloudInvCount, cloudInvAt) = repository.getLastObservedCloudInvoicesTelemetry()
                        val cloudChemCount = repository.getLastObservedCloudChemicalsCount()
                        val (suppressedInv, suppressedChem) = repository.getLastSuppressedCloudCounts()
                        val pendingDeletesPreview = if (callerIsAdmin) repository.getPendingDeletesSummary(5) else emptyList()
                        val pendingDeletesCount = if (callerIsAdmin) BackupManager.getPendingCloudDeletes(context).size else 0
                        val entityCounts = if (callerIsAdmin) {
                            runCatching {
                                runBlocking {
                                    val activeInvoices = database.invoiceDao().getAllInvoicesDirect().count { inv ->
                                        !SyncTimestampPolicy.isDeletedByTombstone(
                                            BackupManager.getDeletedTimestamp(context, "invoices", inv.id),
                                            inv.lastModified
                                        )
                                    }
                                    mapOf<String, Any>(
                                        "customersCount" to database.customerDao().getAllCustomersDirect().size,
                                        "bodiesOfWaterCount" to database.bodyOfWaterDao().getAllBodiesDirect().size,
                                        "poolEquipmentCount" to database.poolEquipmentDao().getAllEquipmentDirect().size,
                                        "chemicalsCount" to database.chemicalDao().getAllChemicalsList().size,
                                        "lastCloudChemicalsCount" to (cloudChemCount ?: -1),
                                        "invoicesCount" to activeInvoices,
                                        "cloudConfirmedInvoicesCount" to repository.countConfirmedLocalInvoices(fbUser.uid),
                                        "lastCloudInvoicesCount" to (cloudInvCount ?: -1),
                                        "lastCloudInvoicesAt" to cloudInvAt,
                                        "suppressedInvoicesCount" to suppressedInv,
                                        "suppressedChemicalsCount" to suppressedChem,
                                        "phonePendingDeletesCount" to pendingDeletesCount,
                                        "phonePendingDeletesPreview" to org.json.JSONArray(pendingDeletesPreview),
                                        "clearedTombstonesCount" to clearedTombstonesCount,
                                        "purgedRemoteOrphansCount" to purgedRemoteOrphansCount,
                                        "reportsCount" to database.serviceReportDao().getAllReportsDirect().size,
                                        "techsCount" to database.technicianDao().getAllTechniciansDirect().size,
                                        "routeStopsCount" to database.routeStopDao().getAllStopsDirect().size,
                                        "workOrdersCount" to repository.workOrders.value.size,
                                        "routeNotesCount" to repository.routeNotes.value.size
                                    )
                                }
                            }.getOrDefault(emptyMap())
                        } else emptyMap()
                        _state.value = _state.value.copy(
                            lastSyncTimestamp = if (syncedFully && confirmedTs > 0L) confirmedTs else _state.value.lastSyncTimestamp,
                            lastSyncMessage = if (syncedFully) {
                                if (clearedTombstonesCount > 0) {
                                    "Cleared $clearedTombstonesCount stale delete filter(s) and synced with Firebase Cloud."
                                } else {
                                    "Synced phone & desktop data with Firebase Cloud (${fbUser.email ?: "signed in"})."
                                }
                            } else {
                                snap.message.ifBlank { "Cloud sync partial warning — check connection or pending items." }
                            }
                        )
                        val resp = JSONObject()
                            .put("ok", true)
                            .put("synced", syncedFully)
                            .put("partialWarning", !syncedFully)
                            .put("woSynced", woOk)
                            .put("revision", BackupManager.getRevision(context))
                            .put("phoneCloudSignedIn", true)
                            .put("phoneCloudEmail", fbUser.email ?: "")
                            .put("phoneCloudUid", fbUser.uid)
                            .put("phoneLastCloudSyncAt", confirmedTs)
                            .put("phonePendingSyncCount", snap.pendingCount)
                            .put("phoneIsSyncing", snap.isSyncing)
                            .put("phoneCloudOnline", snap.isOnline)
                            .put("phoneCloudMessage", snap.message)
                        if (!syncedFully) {
                            resp.put("error", snap.message.ifBlank { "Cloud sync completed with pending items." })
                        }
                        entityCounts.forEach { (k, v) -> resp.put(k, v) }
                        sendJson(
                            output,
                            200,
                            resp,
                            allowedCorsOrigin,
                            isTls
                        )
                    }
                }

                method == "POST" && rawPath == "/api/email-prefs" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = runCatching {
                        if (bodyBytes.isNotEmpty()) JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val store = EmailCredentialsStore(context)
                    val current = store.loadConfig()
                    val nextAllow = if (reqJson.has("allowAdminEmailInBulk")) {
                        reqJson.optBoolean("allowAdminEmailInBulk", current.allowAdminEmailInBulk)
                    } else {
                        current.allowAdminEmailInBulk
                    }
                    store.saveConfig(current.copy(allowAdminEmailInBulk = nextAllow))
                    BackupManager.bumpRevision(context)
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("allowAdminEmailInBulk", nextAllow),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/test-email" -> {
                    socket.soTimeout = 45_000
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = runCatching {
                        if (bodyBytes.isNotEmpty()) JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val emailCfg = EmailCredentialsStore(context).loadConfig()
                    if (!emailCfg.isConfiguredForDirectSend) {
                        val reason = when {
                            !emailCfg.directSendEnabled ->
                                "Direct Email is toggled OFF in Android Settings -> Direct Email Setup."
                            emailCfg.appPassword.replace(" ", "").isBlank() ->
                                "Direct Email App Password is not configured yet in Android Settings -> Direct Email Setup."
                            else ->
                                "Verify your Sender Email and SMTP host/port in Android Settings -> Direct Email Setup."
                        }
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", false)
                                .put("needsConfig", true)
                                .put("error", reason),
                            allowedCorsOrigin,
                            isTls
                        )
                        return
                    }
                    val requestedTarget = reqJson.optString("toEmail", "").trim()
                    val targetEmail = DirectEmailSender.extractValidEmailStrings(
                        requestedTarget.ifBlank { emailCfg.senderEmail }
                    ).firstOrNull().orEmpty()
                    if (targetEmail.isBlank()) {
                        sendJson(
                            output,
                            200,
                            JSONObject().put("ok", false).put("error", "Enter a valid test recipient email address."),
                            allowedCorsOrigin,
                            isTls
                        )
                        return
                    }
                    val testRes = runBlocking {
                        val stripe = database.stripeConfigDao().getConfigDirect()
                        val companyName = stripe?.companyName?.ifBlank { emailCfg.senderName } ?: emailCfg.senderName
                        val companyPhone = stripe?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
                        val plain = "Hello from $companyName!\n\nYour Rainbow Pools Direct SMTP connection (${emailCfg.smtpHost}:${emailCfg.smtpPort}) is verified and ready for individual & bulk HTML email delivery.\n\nQuestions? Call $companyPhone."
                        val safeName = escapeHtml(companyName)
                        val safeHost = escapeHtml(emailCfg.smtpHost)
                        val safeSender = escapeHtml(emailCfg.senderEmail)
                        val safePhone = escapeHtml(companyPhone)
                        val html = "<html><body style=\"font-family:sans-serif;background:#091124;color:#f8fafc;padding:20px;\"><div style=\"max-width:480px;margin:0 auto;background:#131b2e;border:1px solid #233356;border-radius:14px;padding:20px;\"><h2 style=\"margin:0 0 8px 0;color:#38bdf8;\">&#10003; Direct SMTP Verified</h2><p style=\"margin:0 0 10px 0;font-size:14px;line-height:1.5;\"><strong>$safeName</strong> is ready to send full-graphics service reports, invoices, and bulk notices via <code>$safeHost:${emailCfg.smtpPort}</code>.</p><p style=\"margin:0;font-size:12px;color:#94a3b8;\">Sent from $safeSender &bull; $safePhone</p></div></body></html>"
                        DirectEmailSender.sendHtmlEmail(
                            config = emailCfg,
                            toEmail = targetEmail,
                            subject = "SMTP Test Verified — $companyName",
                            plainText = plain,
                            htmlBody = html
                        )
                    }
                    when (testRes) {
                        is EmailDispatchResult.Success -> {
                            sendJson(
                                output,
                                200,
                                JSONObject()
                                    .put("ok", true)
                                    .put("recipient", testRes.recipient)
                                    .put("sender", testRes.sender)
                                    .put("message", "Test email delivered to ${testRes.recipient} via ${emailCfg.smtpHost}:${emailCfg.smtpPort}!"),
                                allowedCorsOrigin,
                                isTls
                            )
                        }
                        is EmailDispatchResult.Failure -> {
                            sendJson(
                                output,
                                200,
                                JSONObject()
                                    .put("ok", false)
                                    .put("error", testRes.userMessage),
                                allowedCorsOrigin,
                                isTls
                            )
                        }
                    }
                }

                method == "GET" && rawPath == "/api/pool-banner.png" -> {
                    val pngBytes = runCatching { ReportShareHelper.getPoolProofPngBytes() }.getOrNull()
                    if (pngBytes != null && pngBytes.isNotEmpty()) {
                        sendResponse(
                            output = output,
                            status = 200,
                            reason = "OK",
                            contentType = "image/png",
                            body = pngBytes,
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                            isTls = isTls
                        )
                    } else {
                        sendResponse(output, 404, "Not Found", "text/plain", ByteArray(0), allowedCorsOrigin, isTls = isTls)
                    }
                }

                method == "GET" && rawPath == "/api/company-logo.jpg" -> {
                    val logoBytes = runCatching { ReportShareHelper.getFoundingLogoJpegBytes(context) }.getOrNull()
                    if (logoBytes != null && logoBytes.isNotEmpty()) {
                        sendResponse(
                            output = output,
                            status = 200,
                            reason = "OK",
                            contentType = "image/jpeg",
                            body = logoBytes,
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                            isTls = isTls
                        )
                    } else {
                        sendResponse(output, 404, "Not Found", "text/plain", ByteArray(0), allowedCorsOrigin, isTls = isTls)
                    }
                }

                method == "GET" && rawPath == "/api/data" -> {
                    val scopeKey = if (!callerIsAdmin && fieldSession != null) {
                        "tech:${fieldSession.technicianId}:${fieldSession.technicianName}"
                    } else {
                        "admin"
                    }
                    val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                    val woRaw = companyPrefs.getString("desktop_work_orders", null)
                    val notesRaw = companyPrefs.getString("desktop_route_notes", null)
                    val versionKey = buildString {
                        append(BackupManager.getRevision(context))
                        append(':')
                        append(companyPrefs.getLong("desktop_work_orders_updated_at", 0L))
                        append(':')
                        append(woRaw?.length ?: 0)
                        append(':')
                        append(companyPrefs.getLong("desktop_route_notes_updated_at", 0L))
                        append(':')
                        append(notesRaw?.length ?: 0)
                    }

                    val existingSnap = apiSnapshotCache[scopeKey]
                    val snapshot = if (existingSnap != null && existingSnap.versionKey == versionKey) {
                        existingSnap
                    } else {
                        synchronized(syncLock) {
                            val doubleCheck = apiSnapshotCache[scopeKey]
                            if (doubleCheck != null && doubleCheck.versionKey == versionKey) {
                                doubleCheck
                            } else {
                                val rawBytes = runBlocking {
                                    repository.refreshWorkOrdersFromPrefs()
                                    repository.refreshRouteNotesFromPrefs()
                                    val snapshotJson = BackupManager.buildSnapshotJson(context, database, bumpRevision = false)
                                    snapshotJson.optJSONObject("stripe_config")?.put("secretKey", "")
                                    val rawCompact = snapshotJson.toString()
                                    val scoped = if (!callerIsAdmin && fieldSession != null) {
                                        scopeBackupForFieldTech(rawCompact, fieldSession)
                                    } else {
                                        rawCompact
                                    }
                                    scoped.toByteArray(StandardCharsets.UTF_8)
                                }
                                val gzBytes = if (rawBytes.size >= GZIP_MIN_BYTES) gzipBytes(rawBytes) else rawBytes
                                val etag = "\"data-${versionKey.hashCode().toUInt().toString(16)}-${rawBytes.size}\""
                                val built = CachedApiSnapshot(
                                    versionKey = versionKey,
                                    etag = etag,
                                    rawBytes = rawBytes,
                                    gzipBytes = gzBytes
                                )
                                if (apiSnapshotCache.size >= 8) apiSnapshotCache.clear()
                                apiSnapshotCache[scopeKey] = built
                                built
                            }
                        }
                    }

                    val cleanInm = ifNoneMatchHeader?.trim()?.removePrefix("W/")?.trim()
                    if (!cleanInm.isNullOrEmpty() && (cleanInm == snapshot.etag || cleanInm == "*")) {
                        sendResponse(
                            output = output,
                            status = 304,
                            reason = "Not Modified",
                            contentType = "application/json; charset=utf-8",
                            body = ByteArray(0),
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = mapOf(
                                "ETag" to snapshot.etag,
                                "Cache-Control" to "no-cache"
                            ),
                            isTls = isTls
                        )
                    } else {
                        _state.value = _state.value.copy(
                            lastSyncTimestamp = System.currentTimeMillis(),
                            lastSyncMessage = if (!callerIsAdmin && fieldSession != null) {
                                "Field Tech (${fieldSession.technicianName}) loaded scoped route data."
                            } else {
                                "Desktop browser loaded live data from phone."
                            }
                        )
                        val useGzip = acceptsGzip && snapshot.rawBytes.size >= GZIP_MIN_BYTES && snapshot.gzipBytes !== snapshot.rawBytes
                        val extraHeaders = if (useGzip) {
                            mapOf(
                                "ETag" to snapshot.etag,
                                "Cache-Control" to "no-cache",
                                "Content-Encoding" to "gzip",
                                "Vary" to "Accept-Encoding"
                            )
                        } else {
                            mapOf(
                                "ETag" to snapshot.etag,
                                "Cache-Control" to "no-cache"
                            )
                        }
                        sendResponse(
                            output = output,
                            status = 200,
                            reason = "OK",
                            contentType = "application/json; charset=utf-8",
                            body = if (useGzip) snapshot.gzipBytes else snapshot.rawBytes,
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = extraHeaders,
                            isTls = isTls
                        )
                    }
                }

                method == "POST" && rawPath == "/api/data" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val bodyText = String(bodyBytes, StandardCharsets.UTF_8)
                    val rootJson = try {
                        JSONObject(bodyText).apply {
                            if (!has("isLiveWifiPush")) put("isLiveWifiPush", true)
                        }
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val (applied, rev) = synchronized(syncLock) {
                        val okApplied = runBlocking {
                            if (!callerIsAdmin && fieldSession != null) {
                                applyFieldTechScopedSync(rootJson, fieldSession)
                            } else {
                                repository.applyJsonFromDesktop(rootJson)
                            }
                        }
                        apiSnapshotCache.clear()
                        val latestRev = BackupManager.getRevision(context)
                        okApplied to latestRev
                    }
                    val count = rootJson.optJSONArray("customers")?.length() ?: 0
                    val woCount = repository.workOrders.value.size
                    val notesCount = repository.routeNotes.value.size
                    val serverNow = System.currentTimeMillis()
                    _state.value = _state.value.copy(
                        lastSyncTimestamp = serverNow,
                        lastSyncMessage = if (!callerIsAdmin && fieldSession != null) {
                            "Synced field updates from ${fieldSession.technicianName}."
                        } else {
                            "Synced edits from desktop ($count customers, $woCount repairs, $notesCount route notes)."
                        }
                    )
                    val fbUserAfterPush = runCatching {
                        if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                        } else null
                    }.getOrNull()
                    val syncSnapAfterPush = repository.syncInfo.value
                    val autoCloudEnabled = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                        .getBoolean("auto_cloud_sync_on_change", true)
                    val entityCounts = if (callerIsAdmin) {
                        runCatching {
                            runBlocking {
                                val activeInvoices = database.invoiceDao().getAllInvoicesDirect().count { inv ->
                                    !SyncTimestampPolicy.isDeletedByTombstone(
                                        BackupManager.getDeletedTimestamp(context, "invoices", inv.id),
                                        inv.lastModified
                                    )
                                }
                                mapOf<String, Any>(
                                    "customersCount" to database.customerDao().getAllCustomersDirect().size,
                                    "bodiesOfWaterCount" to database.bodyOfWaterDao().getAllBodiesDirect().size,
                                    "poolEquipmentCount" to database.poolEquipmentDao().getAllEquipmentDirect().size,
                                    "chemicalsCount" to database.chemicalDao().getAllChemicalsList().size,
                                    "invoicesCount" to activeInvoices,
                                    "reportsCount" to database.serviceReportDao().getAllReportsDirect().size,
                                    "techsCount" to database.technicianDao().getAllTechniciansDirect().size,
                                    "routeStopsCount" to database.routeStopDao().getAllStopsDirect().size
                                )
                            }
                        }.getOrDefault(emptyMap())
                    } else emptyMap()
                    val dataResp = JSONObject()
                        .put("ok", true)
                        .put("applied", applied)
                        .put("revision", rev)
                        .put("workOrdersCount", woCount)
                        .put("routeNotesCount", notesCount)
                        .put("phoneCloudSignedIn", fbUserAfterPush != null)
                        .put("phoneCloudEmail", if (callerIsAdmin) (fbUserAfterPush?.email ?: "") else "")
                        .put("phoneCloudUid", if (callerIsAdmin) (fbUserAfterPush?.uid ?: "") else "")
                        .put("phoneLastCloudSyncAt", syncSnapAfterPush.lastSyncTimestamp)
                        .put("phonePendingSyncCount", syncSnapAfterPush.pendingCount)
                        .put("phoneIsSyncing", syncSnapAfterPush.isSyncing)
                        .put("phoneCloudOnline", syncSnapAfterPush.isOnline)
                        .put("phoneCloudMessage", syncSnapAfterPush.message)
                        .put("cloudAutoSyncTriggered", fbUserAfterPush != null && autoCloudEnabled)
                        .put("serverTimestamp", serverNow)
                    entityCounts.forEach { (k, v) -> dataResp.put(k, v) }
                    sendJson(
                        output,
                        200,
                        dataResp,
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/notify-tech" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    try {
                        val techName = reqJson.optString("technicianName", "").trim().ifBlank { "Field Technician" }
                        val dayOfWeek = reqJson.optString("dayOfWeek", "Monday").trim().ifBlank { "Monday" }
                        val stopCount = reqJson.optInt("stopCount", 0).coerceAtLeast(0)
                        val customNote = reqJson.optString("customNote", "").trim()
                        val message = reqJson.optString("message", "").trim().ifBlank {
                            "Your $dayOfWeek route ($stopCount stops) has been updated by Dispatch."
                        }
                        val helper = NotificationHelper(context)
                        val permissionGranted = helper.isRuntimeNotificationPermissionGranted()
                        val notificationsEnabled = helper.areSystemNotificationsEnabled()
                        val notificationPosted = helper.showRouteUpdatedNotification(
                            technicianName = techName,
                            dayOfWeek = dayOfWeek,
                            stopCount = stopCount,
                            summary = message,
                            customNote = customNote
                        )
                        val savedNote = runBlocking {
                            repository.addRouteStatusNote(
                                dayOfWeek = dayOfWeek,
                                technicianName = techName,
                                statusTag = NotificationHelper.ROUTE_DISPATCH_TAG,
                                message = message.take(600),
                                source = NotificationHelper.ROUTE_DISPATCH_SOURCE,
                                awaitCloudSync = false
                            )
                        }
                        val techPhone = reqJson.optString("phone", "").trim()
                        val sendDirectSms = reqJson.optBoolean("sendSms", false)
                        var smsSent = false
                        var smsError = ""
                        if (sendDirectSms && techPhone.isNotBlank() && SmsAlertService.isTwilioConfigured()) {
                            val smsRes = runBlocking {
                                SmsAlertService.sendDirectSms(
                                    context = context,
                                    recipient = SmsRecipient(name = techName, phone = techPhone, type = "tech"),
                                    message = message
                                )
                            }
                            smsSent = smsRes.success
                            smsError = smsRes.error
                        }
                        val nowTs = System.currentTimeMillis()
                        _state.value = _state.value.copy(
                            lastSyncTimestamp = nowTs,
                            lastSyncMessage = if (smsSent) {
                                "Dispatched $dayOfWeek push + SMS alert to $techName."
                            } else {
                                "Dispatched $dayOfWeek route update push alert to $techName."
                            }
                        )
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", true)
                                .put("notificationPosted", notificationPosted)
                                .put("permissionGranted", permissionGranted)
                                .put("notificationsEnabled", notificationsEnabled)
                                .put("noteSaved", savedNote != null)
                                .put("noteId", savedNote?.id ?: "")
                                .put("smsSent", smsSent)
                                .put("smsError", smsError)
                                .put("twilioConfigured", SmsAlertService.isTwilioConfigured())
                                .put("technicianName", techName)
                                .put("dayOfWeek", dayOfWeek)
                                .put("stopCount", stopCount)
                                .put("serverTimestamp", nowTs),
                            allowedCorsOrigin,
                            isTls
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling /api/notify-tech: ${e.message}", e)
                        sendJson(
                            output,
                            500,
                            JSONObject()
                                .put("ok", false)
                                .put("error", "Failed to dispatch technician route notification"),
                            allowedCorsOrigin,
                            isTls
                        )
                    }
                }

                method == "GET" && rawPath == "/api/sms-status" -> {
                    val histArr = org.json.JSONArray()
                    SmsAlertService.loadHistory(context).take(30).forEach { h ->
                        histArr.put(
                            JSONObject()
                                .put("id", h.id)
                                .put("timestamp", h.timestamp)
                                .put("recipientName", h.recipientName)
                                .put("phone", h.phone)
                                .put("recipientType", h.recipientType)
                                .put("channel", h.channel)
                                .put("status", h.status)
                                .put("preview", h.preview)
                                .put("error", h.error)
                        )
                    }
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("googleMessagesInstalled", NotificationHelper.isGoogleMessagesInstalled(context))
                            .put("preferredChannel", "google_messages")
                            .put("twilioConfigured", SmsAlertService.isTwilioConfigured())
                            .put("fromNumberMasked", SmsAlertService.getMaskedFromNumber())
                            .put("recentHistory", histArr),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/send-sms" -> {
                    socket.soTimeout = 120_000
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val message = reqJson.optString("message", "").trim()
                    val companyName = reqJson.optString("companyName", "Rainbow Pools").trim().ifBlank { "Rainbow Pools" }
                    val dayOfWeek = reqJson.optString("dayOfWeek", "").trim()
                    val recipientsList = mutableListOf<SmsRecipient>()
                    val arr = reqJson.optJSONArray("recipients")
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val ph = o.optString("phone", "").trim()
                            if (ph.isNotBlank()) {
                                recipientsList.add(
                                    SmsRecipient(
                                        name = o.optString("name", "").trim().ifBlank { ph },
                                        phone = ph,
                                        type = o.optString("type", "customer").trim()
                                    )
                                )
                            }
                        }
                    } else {
                        val singlePhone = reqJson.optString("phone", "").trim()
                        if (singlePhone.isNotBlank()) {
                            recipientsList.add(
                                SmsRecipient(
                                    name = reqJson.optString("recipientName", "").trim().ifBlank { singlePhone },
                                    phone = singlePhone,
                                    type = reqJson.optString("recipientType", "customer").trim()
                                )
                            )
                        }
                    }
                    if (recipientsList.size > 1 && !callerIsAdmin) {
                        sendJson(output, 403, JSONObject().put("ok", false).put("error", "Admin access required for bulk SMS broadcasts."), allowedCorsOrigin, isTls)
                        return
                    }
                    if (message.isBlank() || recipientsList.isEmpty()) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Provide at least one recipient phone number and a message."), allowedCorsOrigin, isTls)
                        return
                    }
                    if (!SmsAlertService.isTwilioConfigured()) {
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", false)
                                .put("twilioConfigured", false)
                                .put("fallbackSuggested", true)
                                .put("error", "Twilio SMS secrets are not configured yet. Opening native SMS fallback."),
                            allowedCorsOrigin,
                            isTls
                        )
                        return
                    }
                    val bulk = runBlocking {
                        SmsAlertService.sendBulkDirectSms(
                            context = context,
                            recipients = recipientsList,
                            messageTemplate = message,
                            companyName = companyName,
                            dayOfWeek = dayOfWeek
                        )
                    }
                    val resArr = org.json.JSONArray()
                    bulk.results.forEach { r ->
                        resArr.put(
                            JSONObject()
                                .put("name", r.recipientName)
                                .put("phone", r.phone)
                                .put("success", r.success)
                                .put("sid", r.messageSid)
                                .put("error", r.error)
                        )
                    }
                    val nowTs = System.currentTimeMillis()
                    _state.value = _state.value.copy(
                        lastSyncTimestamp = nowTs,
                        lastSyncMessage = "Sent ${bulk.sentCount}/${bulk.totalAttempted} SMS alert(s) via Twilio."
                    )
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", bulk.sentCount > 0)
                            .put("twilioConfigured", true)
                            .put("totalAttempted", bulk.totalAttempted)
                            .put("sentCount", bulk.sentCount)
                            .put("failedCount", bulk.failedCount)
                            .put("results", resArr),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/open-google-messages" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val message = reqJson.optString("message", "").trim()
                    val companyName = reqJson.optString("companyName", "Rainbow Pools").trim().ifBlank { "Rainbow Pools" }
                    val dayOfWeek = reqJson.optString("dayOfWeek", "").trim()
                    val recipientsList = mutableListOf<SmsRecipient>()
                    val arr = reqJson.optJSONArray("recipients")
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val ph = o.optString("phone", "").trim()
                            if (ph.isNotBlank()) {
                                recipientsList.add(
                                    SmsRecipient(
                                        name = o.optString("name", "").trim().ifBlank { ph },
                                        phone = ph,
                                        type = o.optString("type", "customer").trim()
                                    )
                                )
                            }
                        }
                    } else {
                        val singlePhone = reqJson.optString("phone", "").trim()
                        if (singlePhone.isNotBlank()) {
                            recipientsList.add(
                                SmsRecipient(
                                    name = reqJson.optString("recipientName", "").trim().ifBlank { singlePhone },
                                    phone = singlePhone,
                                    type = reqJson.optString("recipientType", "customer").trim()
                                )
                            )
                        }
                    }
                    if (recipientsList.size > 1 && !callerIsAdmin) {
                        sendJson(output, 403, JSONObject().put("ok", false).put("error", "Admin access required for multi-recipient SMS broadcasts."), allowedCorsOrigin, isTls)
                        return
                    }
                    if (message.isBlank() || recipientsList.isEmpty()) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Provide at least one recipient phone number and a message."), allowedCorsOrigin, isTls)
                        return
                    }
                    val cleanPhones = NotificationHelper.sanitizeSmsPhones(recipientsList.map { it.phone })
                    if (cleanPhones.isEmpty()) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "No valid phone numbers found in recipients."), allowedCorsOrigin, isTls)
                        return
                    }
                    val firstType = recipientsList.firstOrNull()?.type ?: "customer"
                    val finalMessage = if (recipientsList.size == 1) {
                        SmsAlertService.interpolateTemplate(
                            template = message,
                            recipientName = recipientsList[0].name,
                            companyName = companyName,
                            dayOfWeek = dayOfWeek
                        )
                    } else {
                        val genericName = if (firstType == "tech") "team" else "valued customer"
                        SmsAlertService.interpolateTemplate(
                            template = message,
                            recipientName = genericName,
                            companyName = companyName,
                            dayOfWeek = dayOfWeek
                        )
                    }
                    val recipientLabel = if (recipientsList.size == 1) {
                        recipientsList[0].name
                    } else {
                        "${recipientsList.size} Contacts (Group Draft)"
                    }
                    val phoneSummary = if (cleanPhones.size == 1) {
                        SmsAlertService.formatToE164(cleanPhones[0]).ifBlank { cleanPhones[0] }
                    } else {
                        "${cleanPhones.size} numbers"
                    }
                    val gmInstalled = NotificationHelper.isGoogleMessagesInstalled(context)
                    val notificationPosted = NotificationHelper(context).showGoogleMessagesHandoffNotification(
                        recipientLabel = recipientLabel,
                        message = finalMessage,
                        phones = cleanPhones
                    )
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        NotificationHelper.launchGoogleMessagesComposer(
                            context = context,
                            phones = cleanPhones,
                            message = finalMessage,
                            chooserTitle = "Send via Google Messages"
                        )
                    }
                    SmsAlertService.recordGoogleMessagesHandoff(
                        context = context,
                        recipientName = recipientLabel,
                        phone = phoneSummary,
                        recipientType = firstType,
                        message = finalMessage,
                        viaWifiDirect = true
                    )
                    val nowTs = System.currentTimeMillis()
                    _state.value = _state.value.copy(
                        lastSyncTimestamp = nowTs,
                        lastSyncMessage = "Opened Google Messages on phone for $recipientLabel."
                    )
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("googleMessagesInstalled", gmInstalled)
                            .put("launchedOnPhone", true)
                            .put("notificationPosted", notificationPosted)
                            .put("recipientCount", cleanPhones.size)
                            .put("recipientLabel", recipientLabel)
                            .put("phoneSummary", phoneSummary)
                            .put("channel", if (gmInstalled) "Google Messages (Wi-Fi Direct)" else "Phone SMS (Wi-Fi Direct)"),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "GET" && rawPath == "/api/chat/state" -> {
                    val chatRepo = com.example.data.repository.CompanyChatRepository.getInstance(context)
                    val chArr = org.json.JSONArray()
                    chatRepo.channels.value.forEach { chArr.put(it.toJson()) }
                    val msgArr = org.json.JSONArray()
                    chatRepo.messages.value.takeLast(250).forEach { msgArr.put(it.toJson()) }
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", true)
                            .put("channels", chArr)
                            .put("messages", msgArr)
                            .put("serverTime", System.currentTimeMillis()),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/chat/channel" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val name = reqJson.optString("name", "").trim()
                    if (name.isBlank()) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Channel name is required"), allowedCorsOrigin, isTls)
                        return
                    }
                    val type = reqJson.optString("channelType", "SIDE_CHAT").trim()
                    val topic = reqJson.optString("topic", "").trim()
                    val createdById = reqJson.optString("createdById", "office_web").trim()
                    val createdByName = reqJson.optString("createdByName", "Office Manager").trim()
                    val mIdsArr = reqJson.optJSONArray("memberIds") ?: org.json.JSONArray()
                    val mNamesArr = reqJson.optJSONArray("memberNames") ?: org.json.JSONArray()
                    val memberIds = buildList {
                        for (i in 0 until mIdsArr.length()) {
                            val v = mIdsArr.optString(i, "").trim()
                            if (v.isNotEmpty()) add(v)
                        }
                    }
                    val memberNames = buildList {
                        for (i in 0 until mNamesArr.length()) {
                            val v = mNamesArr.optString(i, "").trim()
                            if (v.isNotEmpty()) add(v)
                        }
                    }
                    val chatRepo = com.example.data.repository.CompanyChatRepository.getInstance(context)
                    val created = chatRepo.createCustomChannelFromRaw(
                        name = name,
                        channelType = type,
                        topic = topic,
                        createdById = createdById,
                        createdByName = createdByName,
                        memberIds = memberIds,
                        memberNames = memberNames
                    )
                    sendJson(
                        output,
                        200,
                        JSONObject().put("ok", true).put("channel", created.toJson()),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/chat/message" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val channelId = reqJson.optString("channelId", "").trim()
                    val text = reqJson.optString("text", "").trim()
                    if (channelId.isBlank() || text.isBlank()) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "channelId and text are required"), allowedCorsOrigin, isTls)
                        return
                    }
                    val chatRepo = com.example.data.repository.CompanyChatRepository.getInstance(context)
                    val msg = chatRepo.sendMessage(
                        channelId = channelId,
                        senderId = reqJson.optString("senderId", "office_web").trim(),
                        senderName = reqJson.optString("senderName", "Office Manager").trim(),
                        senderTruck = reqJson.optString("senderTruck", "Office").trim(),
                        text = text,
                        replyToMessageId = reqJson.optString("replyToMessageId", "").trim(),
                        replyToSender = reqJson.optString("replyToSender", "").trim(),
                        replyToPreview = reqJson.optString("replyToPreview", "").trim()
                    )
                    if (msg == null) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Unable to send message"), allowedCorsOrigin, isTls)
                    } else {
                        sendJson(output, 200, JSONObject().put("ok", true).put("message", msg.toJson()), allowedCorsOrigin, isTls)
                    }
                }

                method == "POST" && rawPath == "/api/chat/react" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val messageId = reqJson.optString("messageId", "").trim()
                    val emoji = reqJson.optString("emoji", "").trim()
                    val reactorName = reqJson.optString("reactorName", "Office").trim()
                    val chatRepo = com.example.data.repository.CompanyChatRepository.getInstance(context)
                    val updated = chatRepo.toggleReaction(messageId, emoji, reactorName)
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", updated != null)
                            .apply { if (updated != null) put("message", updated.toJson()) },
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "POST" && rawPath == "/api/chat/delete-channel" -> {
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("ok", false).put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val channelId = reqJson.optString("channelId", "").trim()
                    val chatRepo = com.example.data.repository.CompanyChatRepository.getInstance(context)
                    val deleted = chatRepo.deleteChannel(channelId)
                    sendJson(output, 200, JSONObject().put("ok", deleted), allowedCorsOrigin, isTls)
                }

                method == "POST" && rawPath == "/api/send-bulk-email" -> {
                    socket.soTimeout = 180_000
                    val bodyBytes = readExactBytes(input, contentLength)
                    val reqJson = try {
                        JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
                    } catch (_: Exception) {
                        sendJson(output, 400, JSONObject().put("error", "Invalid JSON payload"), allowedCorsOrigin, isTls)
                        return
                    }
                    val emailCfg = EmailCredentialsStore(context).loadConfig()
                    if (!emailCfg.isConfiguredForDirectSend) {
                        sendJson(
                            output,
                            200,
                            JSONObject()
                                .put("ok", false)
                                .put("needsConfig", true)
                                .put("sentCount", 0)
                                .put("failedCount", 0)
                                .put("skippedCount", 0)
                                .put(
                                    "error",
                                    "Direct Email App Password is not configured yet in Android Settings -> Direct Email Setup."
                                ),
                            allowedCorsOrigin,
                            isTls
                        )
                        return
                    }

                    val mode = reqJson.optString("mode", "notice")
                    val includeSenderEmails = if (reqJson.has("includeSenderEmails")) {
                        reqJson.optBoolean("includeSenderEmails", false)
                    } else {
                        emailCfg.allowAdminEmailInBulk
                    }
                    var sentCount = 0
                    var failedCount = 0
                    var skippedCount = 0
                    var photosAttachedCount = 0
                    var totalReportsInBatch = 0
                    var authFailed = false
                    var firstError = ""
                    val errorEntries = org.json.JSONArray()
                    val sentRecipientsJson = org.json.JSONArray()

                    fun addErrorEntry(email: String, name: String, reason: String) {
                        errorEntries.put(
                            JSONObject()
                                .put("email", email)
                                .put("name", name)
                                .put("reason", reason)
                        )
                        if (firstError.isBlank()) firstError = reason
                    }

                    runBlocking {
                        val stripe = database.stripeConfigDao().getConfigDirect()
                        val leadTechEmails = database.technicianDao().getAllTechniciansDirect()
                            .filter { it.isLead }
                            .map { it.email.trim().lowercase() }
                        val senderExclusions = if (includeSenderEmails) {
                            emptySet()
                        } else {
                            buildSet {
                                add(emailCfg.senderEmail.trim().lowercase())
                                add(emailCfg.replyToEmail.trim().lowercase())
                                stripe?.companyEmail?.trim()?.lowercase()?.let { add(it) }
                                addAll(leadTechEmails)
                                remove("")
                            }
                        }

                        if (mode == "service_reports") {
                            val toEmailOverride = reqJson.optString("toEmail", "").trim()
                            val reportIdsArr = reqJson.optJSONArray("reportIds")
                            val wantedIds = mutableSetOf<String>()
                            if (reportIdsArr != null) {
                                for (i in 0 until reportIdsArr.length()) {
                                    val id = reportIdsArr.optString(i)
                                    if (id.isNotBlank()) wantedIds.add(id)
                                }
                            }
                            val allReports = database.serviceReportDao().getAllReportsDirect()
                            val allCusts = database.customerDao().getAllCustomersDirect().associateBy { it.id }
                            val companyName = stripe?.companyName?.ifBlank { emailCfg.senderName } ?: emailCfg.senderName
                            val companyPhone = stripe?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
                            val paramsRaw = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                                .getString("chemical_parameters", null)
                            val params = com.example.data.model.CompanyChemicalParameters.fromJson(paramsRaw)

                            val targetReports = if (wantedIds.isNotEmpty()) {
                                allReports.filter { wantedIds.contains(it.id) }
                            } else {
                                val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
                                val recent = allReports.filter { it.serviceTimestamp >= cutoff }
                                val unsentRecent = recent.filter { it.sentToCustomerTimestamp == null }
                                (if (unsentRecent.isNotEmpty()) unsentRecent else recent)
                                    .distinctBy { it.customerId }
                            }
                            val isExplicitSingleSend = targetReports.size == 1 && toEmailOverride.contains("@")
                            val reportById = targetReports.associateBy { it.id }
                            val batchItems = mutableListOf<BulkEmailItem>()

                            for (report in targetReports) {
                                val rawCustEmail = if (isExplicitSingleSend) {
                                    toEmailOverride
                                } else {
                                    allCusts[report.customerId]?.email?.trim().orEmpty()
                                }
                                val validEmails = DirectEmailSender.extractValidEmailStrings(rawCustEmail)
                                if (validEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(rawCustEmail, report.customerName, "Missing or invalid email for ${report.customerName}")
                                    continue
                                }
                                val eligibleEmails = if (isExplicitSingleSend) {
                                    validEmails
                                } else {
                                    validEmails.filterNot { senderExclusions.contains(it.lowercase()) }
                                }
                                if (eligibleEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(validEmails.first(), report.customerName, "Skipped sender/admin email (${validEmails.first()})")
                                    continue
                                }
                                val custEmail = eligibleEmails.joinToString(", ")
                                val htmlBody = ReportShareHelper.formatHtmlReport(
                                    report = report,
                                    context = context,
                                    companyName = companyName,
                                    parameters = params,
                                    senderEmail = emailCfg.senderEmail,
                                    companyPhone = companyPhone,
                                    inlineCidId = ReportShareHelper.POOL_PROOF_CID
                                )
                                val plainBody = ReportShareHelper.formatReportText(
                                    report = report,
                                    companyName = companyName,
                                    parameters = params
                                )
                                val inlineImg = ReportShareHelper.buildReportInlineAttachment(
                                    context = context,
                                    report = report,
                                    contentId = ReportShareHelper.POOL_PROOF_CID
                                )
                                totalReportsInBatch++
                                if (inlineImg.mimeType == "image/jpeg") {
                                    photosAttachedCount++
                                }
                                val subject = "Your Pool Is Now Sparkling Clean! — ${report.customerName} (${ReportShareHelper.formatShortDate(report.serviceTimestamp)})"
                                batchItems.add(
                                    BulkEmailItem(
                                        id = report.id,
                                        recipientEmail = custEmail,
                                        recipientName = report.customerName,
                                        subject = subject,
                                        plainText = plainBody,
                                        htmlBody = htmlBody,
                                        inlineImages = listOf(inlineImg)
                                    )
                                )
                            }

                            if (batchItems.isNotEmpty()) {
                                val batchRes = DirectEmailSender.sendBatchHtmlEmails(
                                    config = emailCfg,
                                    items = batchItems
                                )
                                sentCount += batchRes.sentCount
                                failedCount += batchRes.failedCount
                                skippedCount += batchRes.skippedCount
                                authFailed = batchRes.authFailed
                                if (firstError.isBlank() && batchRes.firstError.isNotBlank()) {
                                    firstError = batchRes.firstError
                                }
                                batchRes.sentRecipients.forEach { sentRecipientsJson.put(it) }
                                batchRes.failedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                                batchRes.skippedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }

                                val now = System.currentTimeMillis()
                                batchRes.sentIds.forEach { sentReportId ->
                                    reportById[sentReportId]?.let { sentReport ->
                                        database.serviceReportDao().insertReport(
                                            sentReport.copy(
                                                sentToCustomerTimestamp = now,
                                                lastModified = now
                                            )
                                        )
                                    }
                                }
                            }
                            if (sentCount > 0) BackupManager.bumpRevision(context)
                        } else if (mode == "invoices") {
                            val toEmailOverride = reqJson.optString("toEmail", "").trim()
                            val invIdsArr = reqJson.optJSONArray("invoiceIds")
                            val wantedIds = mutableSetOf<String>()
                            if (invIdsArr != null) {
                                for (i in 0 until invIdsArr.length()) {
                                    val id = invIdsArr.optString(i)
                                    if (id.isNotBlank()) wantedIds.add(id)
                                }
                            }
                            val inlineInvObj = reqJson.optJSONObject("invoice")
                            val inlineInvoice = inlineInvObj?.let { obj ->
                                runCatching {
                                    val now = System.currentTimeMillis()
                                    val invId = obj.optString("id", "").trim().ifBlank { "inv_$now" }
                                    com.example.data.model.Invoice(
                                        id = invId,
                                        invoiceNumber = obj.optString("invoiceNumber", "INV-${now.toString().takeLast(6)}").ifBlank { "INV-${now.toString().takeLast(6)}" },
                                        customerId = obj.optString("customerId", ""),
                                        customerName = obj.optString("customerName", "Pool Client").ifBlank { "Pool Client" },
                                        customerEmail = obj.optString("customerEmail", toEmailOverride).trim(),
                                        amount = obj.optDouble("amount", 0.0),
                                        issueDate = obj.optLong("issueDate", now).takeIf { it > 0L } ?: now,
                                        dueDate = obj.optLong("dueDate", now + 14L * 86_400_000L).takeIf { it > 0L } ?: (now + 14L * 86_400_000L),
                                        status = obj.optString("status", "PENDING").ifBlank { "PENDING" },
                                        description = obj.optString("description", "Pool Service & Repair").ifBlank { "Pool Service & Repair" },
                                        stripeCheckoutUrl = obj.optString("stripeCheckoutUrl", ""),
                                        stripePaymentIntentId = obj.optString("stripePaymentIntentId", ""),
                                        paymentMethod = obj.optString("paymentMethod", com.example.util.DirectFundingConfig.DEFAULT_PAYMENT_METHOD),
                                        paidDate = if (obj.has("paidDate") && !obj.isNull("paidDate")) obj.optLong("paidDate", 0L).takeIf { it > 0L } else null,
                                        lastModified = obj.optLong("lastModified", now).takeIf { it > 0L } ?: now
                                    )
                                }.getOrNull()
                            }
                            if (inlineInvoice != null) {
                                val existingInDb = database.invoiceDao().getAllInvoicesDirect().find { it.id == inlineInvoice.id }
                                if (existingInDb == null || inlineInvoice.lastModified >= existingInDb.lastModified) {
                                    database.invoiceDao().insertInvoice(inlineInvoice)
                                    BackupManager.bumpRevision(context)
                                }
                                wantedIds.add(inlineInvoice.id)
                            }
                            val allInvoices = database.invoiceDao().getAllInvoicesDirect()
                            val allCusts = database.customerDao().getAllCustomersDirect().associateBy { it.id }
                            val companyName = stripe?.companyName?.ifBlank { emailCfg.senderName } ?: emailCfg.senderName
                            val companyPhone = stripe?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
                            val targetInvoices = when {
                                wantedIds.isNotEmpty() -> {
                                    val fromDb = allInvoices.filter { wantedIds.contains(it.id) }
                                    if (fromDb.isNotEmpty()) fromDb else listOfNotNull(inlineInvoice)
                                }
                                inlineInvoice != null -> listOf(inlineInvoice)
                                else -> allInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }
                            }
                            val isExplicitSingleSend = targetInvoices.size == 1 && toEmailOverride.contains("@")
                            val batchItems = mutableListOf<BulkEmailItem>()

                            for (invoice in targetInvoices) {
                                val rawCustEmail = when {
                                    isExplicitSingleSend -> toEmailOverride
                                    invoice.customerEmail.contains("@") -> invoice.customerEmail.trim()
                                    else -> allCusts[invoice.customerId]?.email?.trim().orEmpty()
                                }
                                val validEmails = DirectEmailSender.extractValidEmailStrings(rawCustEmail)
                                if (validEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(rawCustEmail, invoice.customerName, "Missing or invalid email for ${invoice.customerName}")
                                    continue
                                }
                                val eligibleEmails = if (isExplicitSingleSend) {
                                    validEmails
                                } else {
                                    validEmails.filterNot { senderExclusions.contains(it.lowercase()) }
                                }
                                if (eligibleEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(validEmails.first(), invoice.customerName, "Skipped sender/admin email (${validEmails.first()})")
                                    continue
                                }
                                val custEmail = eligibleEmails.joinToString(", ")
                                val fundingCfg = com.example.util.DirectFundingPreferences.load(
                                    context = context,
                                    tenantId = invoice.tenantId,
                                    fallbackEmail = emailCfg.senderEmail,
                                    fallbackPhone = companyPhone
                                )
                                val htmlBody = ReportShareHelper.formatHtmlInvoice(
                                    invoice = invoice,
                                    companyName = companyName,
                                    senderEmail = emailCfg.senderEmail,
                                    companyPhone = companyPhone,
                                    fundingConfig = fundingCfg,
                                    context = context
                                )
                                val plainBody = ReportShareHelper.formatInvoiceText(
                                    invoice = invoice,
                                    companyName = companyName,
                                    senderEmail = emailCfg.senderEmail,
                                    companyPhone = companyPhone,
                                    fundingConfig = fundingCfg
                                )
                                val subject = "Invoice ${invoice.invoiceNumber} — $companyName ($${String.format(java.util.Locale.US, "%,.2f", invoice.amount)})"
                                batchItems.add(
                                    BulkEmailItem(
                                        id = invoice.id,
                                        recipientEmail = custEmail,
                                        recipientName = invoice.customerName,
                                        subject = subject,
                                        plainText = plainBody,
                                        htmlBody = htmlBody
                                    )
                                )
                            }

                            if (batchItems.isNotEmpty()) {
                                val batchRes = DirectEmailSender.sendBatchHtmlEmails(
                                    config = emailCfg,
                                    items = batchItems
                                )
                                sentCount += batchRes.sentCount
                                failedCount += batchRes.failedCount
                                skippedCount += batchRes.skippedCount
                                authFailed = batchRes.authFailed
                                if (firstError.isBlank() && batchRes.firstError.isNotBlank()) {
                                    firstError = batchRes.firstError
                                }
                                batchRes.sentRecipients.forEach { sentRecipientsJson.put(it) }
                                batchRes.failedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                                batchRes.skippedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                            }
                        } else if (mode == "repair_report") {
                            val toEmailOverride = reqJson.optString("toEmail", "").trim()
                            val woId = reqJson.optString("workOrderId", "").trim()
                            val inlineWoObj = reqJson.optJSONObject("workOrder")
                            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                            val storedWorkOrders = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(
                                companyPrefs.getString("desktop_work_orders", null)
                            )
                            val resolvedWo = inlineWoObj?.let {
                                runCatching { com.example.data.model.WorkOrderJsonCodec.fromJsonObject(it) }.getOrNull()
                            } ?: storedWorkOrders.find { it.id == woId }

                            if (resolvedWo == null) {
                                skippedCount++
                                addErrorEntry(toEmailOverride, "Repair Work Order", "Repair work order not found (id=${woId.ifBlank { "missing" }}).")
                            } else {
                                val matchedCust = database.customerDao().getAllCustomersDirect()
                                    .find { it.id == resolvedWo.customerId }
                                val rawCustEmail = toEmailOverride.ifBlank { matchedCust?.email?.trim().orEmpty() }
                                val validEmails = DirectEmailSender.extractValidEmailStrings(rawCustEmail)
                                if (validEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(
                                        rawCustEmail,
                                        resolvedWo.customerName,
                                        "Missing or invalid email address for ${resolvedWo.customerName}"
                                    )
                                } else {
                                    val custEmail = validEmails.joinToString(", ")
                                    val companyName = stripe?.companyName?.ifBlank { emailCfg.senderName } ?: emailCfg.senderName
                                    val companyPhone = stripe?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
                                    val inlinePhotos = ReportShareHelper.buildRepairReportInlineAttachments(resolvedWo)
                                    val htmlBody = ReportShareHelper.formatRepairReportHtml(
                                        workOrder = resolvedWo,
                                        companyName = companyName,
                                        senderEmail = emailCfg.senderEmail,
                                        companyPhone = companyPhone,
                                        useCidPhotos = inlinePhotos.isNotEmpty()
                                    )
                                    val plainBody = ReportShareHelper.formatRepairReportPlainText(
                                        workOrder = resolvedWo,
                                        companyName = companyName,
                                        companyPhone = companyPhone
                                    )
                                    val subject = "${resolvedWo.category} Completed — $companyName Repair Report"
                                    val batchRes = DirectEmailSender.sendBatchHtmlEmails(
                                        config = emailCfg,
                                        items = listOf(
                                            BulkEmailItem(
                                                id = resolvedWo.id,
                                                recipientEmail = custEmail,
                                                recipientName = resolvedWo.customerName,
                                                subject = subject,
                                                plainText = plainBody,
                                                htmlBody = htmlBody,
                                                inlineImages = inlinePhotos
                                            )
                                        )
                                    )
                                    sentCount += batchRes.sentCount
                                    failedCount += batchRes.failedCount
                                    skippedCount += batchRes.skippedCount
                                    authFailed = batchRes.authFailed
                                    if (firstError.isBlank() && batchRes.firstError.isNotBlank()) {
                                        firstError = batchRes.firstError
                                    }
                                    batchRes.sentRecipients.forEach { sentRecipientsJson.put(it) }
                                    batchRes.failedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                                    batchRes.skippedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }

                                    if (batchRes.sentCount > 0) {
                                        val now = System.currentTimeMillis()
                                        val sentRep = resolvedWo.effectiveReport().copy(
                                            sentToCustomerAt = now,
                                            customerNotified = true,
                                            lastModified = now
                                        )
                                        val updatedWo = resolvedWo.copy(
                                            serviceReport = sentRep,
                                            lastModified = now
                                        )
                                        val mergedList = storedWorkOrders.toMutableList()
                                        val existingIdx = mergedList.indexOfFirst { it.id == updatedWo.id }
                                        if (existingIdx >= 0) mergedList[existingIdx] = updatedWo else mergedList.add(0, updatedWo)
                                        repository.saveWorkOrdersList(mergedList)
                                        BackupManager.bumpRevision(context)
                                    }
                                }
                            }
                        } else if (mode == "repair_proposal") {
                            val toEmailOverride = reqJson.optString("toEmail", "").trim()
                            val woId = reqJson.optString("workOrderId", "").trim()
                            val inlineWoObj = reqJson.optJSONObject("workOrder")
                            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                            val storedWorkOrders = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(
                                companyPrefs.getString("desktop_work_orders", null)
                            )
                            val resolvedWo = inlineWoObj?.let {
                                runCatching { com.example.data.model.WorkOrderJsonCodec.fromJsonObject(it) }.getOrNull()
                            } ?: storedWorkOrders.find { it.id == woId }

                            val resolvedBreakdown = resolvedWo?.estimateBreakdown
                            if (resolvedWo == null || resolvedBreakdown == null) {
                                skippedCount++
                                addErrorEntry(
                                    toEmailOverride,
                                    resolvedWo?.customerName ?: "Repair Proposal",
                                    "Estimate breakdown not found for work order (id=${woId.ifBlank { "missing" }})."
                                )
                            } else {
                                val matchedCust = database.customerDao().getAllCustomersDirect()
                                    .find { it.id == resolvedWo.customerId }
                                val rawCustEmail = toEmailOverride.ifBlank { matchedCust?.email?.trim().orEmpty() }
                                val validEmails = DirectEmailSender.extractValidEmailStrings(rawCustEmail)
                                if (validEmails.isEmpty()) {
                                    skippedCount++
                                    addErrorEntry(
                                        rawCustEmail,
                                        resolvedWo.customerName,
                                        "Missing or invalid email address for ${resolvedWo.customerName}"
                                    )
                                } else {
                                    val custEmail = validEmails.joinToString(", ")
                                    val companyName = reqJson.optString("companyName", "").trim()
                                        .ifBlank { stripe?.companyName?.ifBlank { emailCfg.senderName } ?: emailCfg.senderName }
                                    val companyPhone = reqJson.optString("companyPhone", "").trim()
                                        .ifBlank { stripe?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485" }
                                    val branding = com.example.data.model.CompanyBranding(
                                        companyName = companyName,
                                        supportPhone = companyPhone,
                                        supportEmail = emailCfg.senderEmail,
                                        primaryColorHex = reqJson.optString("primaryColorHex", "#0B2257"),
                                        secondaryColorHex = reqJson.optString("secondaryColorHex", "#0284C7")
                                    )
                                    val custAddr = reqJson.optString("customerAddress", "").trim()
                                        .ifBlank { matchedCust?.address?.trim().orEmpty() }
                                    val htmlBody = IntelligentEstimatingEngine.formatBrandedProposalHtml(
                                        workOrder = resolvedWo,
                                        breakdown = resolvedBreakdown,
                                        branding = branding,
                                        customerAddress = custAddr,
                                        senderEmail = emailCfg.senderEmail
                                    )
                                    val plainBody = IntelligentEstimatingEngine.formatEstimatePlainText(
                                        workOrder = resolvedWo,
                                        breakdown = resolvedBreakdown,
                                        companyName = companyName,
                                        companyPhone = companyPhone
                                    )
                                    val propNo = resolvedBreakdown.proposalNumber.ifBlank {
                                        IntelligentEstimatingEngine.generateProposalNumber(
                                            resolvedBreakdown.estimateId,
                                            resolvedBreakdown.createdAtMillis
                                        )
                                    }
                                    val isSignedProposal = resolvedBreakdown.signedByName.isNotBlank() ||
                                        resolvedBreakdown.approvalStatus == com.example.data.model.EstimateApprovalStatus.APPROVED
                                    val subject = if (isSignedProposal) {
                                        "Signed Proposal $propNo: ${resolvedWo.category} - $companyName"
                                    } else {
                                        "Proposal $propNo: ${resolvedWo.category} - $companyName"
                                    }
                                    val batchRes = DirectEmailSender.sendBatchHtmlEmails(
                                        config = emailCfg,
                                        items = listOf(
                                            BulkEmailItem(
                                                id = resolvedWo.id,
                                                recipientEmail = custEmail,
                                                recipientName = resolvedWo.customerName,
                                                subject = subject,
                                                plainText = plainBody,
                                                htmlBody = htmlBody
                                            )
                                        )
                                    )
                                    sentCount += batchRes.sentCount
                                    failedCount += batchRes.failedCount
                                    skippedCount += batchRes.skippedCount
                                    authFailed = batchRes.authFailed
                                    if (firstError.isBlank() && batchRes.firstError.isNotBlank()) {
                                        firstError = batchRes.firstError
                                    }
                                    batchRes.sentRecipients.forEach { sentRecipientsJson.put(it) }
                                    batchRes.failedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                                    batchRes.skippedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }

                                    if (batchRes.sentCount > 0) {
                                        val now = System.currentTimeMillis()
                                        val nextStatus = if (resolvedBreakdown.approvalStatus == com.example.data.model.EstimateApprovalStatus.DRAFT) {
                                            com.example.data.model.EstimateApprovalStatus.SENT_TO_CUSTOMER
                                        } else {
                                            resolvedBreakdown.approvalStatus
                                        }
                                        val updatedWo = resolvedWo.copy(
                                            estimateBreakdown = resolvedBreakdown.copy(
                                                proposalNumber = propNo,
                                                approvalStatus = nextStatus,
                                                updatedAtMillis = now
                                            ),
                                            lastModified = now
                                        )
                                        val mergedList = storedWorkOrders.toMutableList()
                                        val existingIdx = mergedList.indexOfFirst { it.id == updatedWo.id }
                                        if (existingIdx >= 0) mergedList[existingIdx] = updatedWo else mergedList.add(0, updatedWo)
                                        repository.saveWorkOrdersList(mergedList)
                                        BackupManager.bumpRevision(context)
                                    }
                                }
                            }
                        } else {
                            val subjectTpl = reqJson.optString("subject", "Rainbow Pools Customer Notice")
                            val htmlTpl = reqJson.optString("htmlTemplate", "").ifBlank {
                                reqJson.optString("html", "")
                            }
                            val plainTpl = reqJson.optString("plainTemplate", "").ifBlank {
                                reqJson.optString("plain", "")
                            }
                            val recipientsArr = reqJson.optJSONArray("recipients")
                            val bannerAttachment = buildList {
                                if (htmlTpl.contains("cid:${ReportShareHelper.POOL_PROOF_CID}")) {
                                    val pngBytes = runCatching { ReportShareHelper.getPoolProofPngBytes() }.getOrNull()
                                    if (pngBytes != null && pngBytes.isNotEmpty()) {
                                        add(
                                            InlineImageAttachment(
                                                contentId = ReportShareHelper.POOL_PROOF_CID,
                                                bytes = pngBytes,
                                                mimeType = "image/png",
                                                fileName = "sparkling-clean-pool.png"
                                            )
                                        )
                                    }
                                }
                                if (htmlTpl.contains("cid:${ReportShareHelper.COMPANY_LOGO_CID}")) {
                                    val logoBytes = runCatching { ReportShareHelper.getFoundingLogoJpegBytes(context) }.getOrNull()
                                    if (logoBytes != null && logoBytes.isNotEmpty()) {
                                        add(
                                            InlineImageAttachment(
                                                contentId = ReportShareHelper.COMPANY_LOGO_CID,
                                                bytes = logoBytes,
                                                mimeType = "image/jpeg",
                                                fileName = "company-logo.jpg"
                                            )
                                        )
                                    }
                                }
                            }

                            val batchItems = mutableListOf<BulkEmailItem>()
                            if (recipientsArr != null) {
                                val seenNoticeEmails = mutableSetOf<String>()
                                val cappedCount = minOf(recipientsArr.length(), MAX_BULK_RECIPIENTS)
                                for (i in 0 until cappedCount) {
                                    val rObj = recipientsArr.optJSONObject(i) ?: continue
                                    val rawEmail = rObj.optString("email").trim()
                                    val cName = rObj.optString("name", "Valued Customer").ifBlank { "Valued Customer" }
                                    val validEmails = DirectEmailSender.extractValidEmailStrings(rawEmail)
                                    if (validEmails.isEmpty()) {
                                        skippedCount++
                                        addErrorEntry(rawEmail, cName, "Invalid email address for $cName (${rawEmail.ifBlank { "empty" }})")
                                        continue
                                    }
                                    val eligibleEmails = validEmails.filterNot { senderExclusions.contains(it.lowercase()) }
                                    if (eligibleEmails.isEmpty()) {
                                        skippedCount++
                                        addErrorEntry(validEmails.first(), cName, "Skipped sender/admin email (${validEmails.first()})")
                                        continue
                                    }
                                    val uniqueEmails = eligibleEmails.filter { seenNoticeEmails.add(it.lowercase()) }
                                    if (uniqueEmails.isEmpty()) {
                                        skippedCount++
                                        continue
                                    }
                                    val email = uniqueEmails.joinToString(", ")
                                    val cAddr = rObj.optString("address", "Your Pool Residence").ifBlank { "Your Pool Residence" }
                                    val cDay = rObj.optString("serviceDayOfWeek", "Weekly Route").ifBlank { "Weekly Route" }

                                    val safeHtmlName = escapeHtml(cName)
                                    val safeHtmlAddr = escapeHtml(cAddr)
                                    val safeHtmlDay = escapeHtml(cDay)

                                    val personalizedHtml = htmlTpl
                                        .replace("{{CUSTOMER_NAME}}", safeHtmlName)
                                        .replace("{{CUSTOMER_ADDRESS}}", safeHtmlAddr)
                                        .replace("{{SERVICE_DAY}}", safeHtmlDay)
                                    val personalizedPlain = plainTpl
                                        .replace("{{CUSTOMER_NAME}}", cName)
                                        .replace("{{CUSTOMER_ADDRESS}}", cAddr)
                                        .replace("{{SERVICE_DAY}}", cDay)
                                    val personalizedSubject = subjectTpl
                                        .replace("{{CUSTOMER_NAME}}", cName)

                                    batchItems.add(
                                        BulkEmailItem(
                                            id = "notice_$i",
                                            recipientEmail = email,
                                            recipientName = cName,
                                            subject = personalizedSubject,
                                            plainText = personalizedPlain,
                                            htmlBody = personalizedHtml,
                                            inlineImages = bannerAttachment
                                        )
                                    )
                                }
                            }

                            if (batchItems.isNotEmpty()) {
                                val batchRes = DirectEmailSender.sendBatchHtmlEmails(
                                    config = emailCfg,
                                    items = batchItems
                                )
                                sentCount += batchRes.sentCount
                                failedCount += batchRes.failedCount
                                skippedCount += batchRes.skippedCount
                                authFailed = batchRes.authFailed
                                if (firstError.isBlank() && batchRes.firstError.isNotBlank()) {
                                    firstError = batchRes.firstError
                                }
                                batchRes.sentRecipients.forEach { sentRecipientsJson.put(it) }
                                batchRes.failedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                                batchRes.skippedItems.forEach { addErrorEntry(it.recipientEmail, it.recipientName, it.reason) }
                            }
                        }
                    }

                    if (sentCount == 0 && failedCount == 0 && firstError.isBlank()) {
                        firstError = if (skippedCount > 0) {
                            "All $skippedCount recipient(s) were skipped (invalid format or matching sender/admin email)."
                        } else {
                            "No eligible recipients matched for this bulk email."
                        }
                    }

                    _state.value = _state.value.copy(
                        lastSyncTimestamp = System.currentTimeMillis(),
                        lastSyncMessage = "Bulk email completed ($sentCount sent, $failedCount failed${if (skippedCount > 0) ", $skippedCount skipped" else ""})."
                    )
                    sendJson(
                        output,
                        200,
                        JSONObject()
                            .put("ok", sentCount > 0 && failedCount == 0)
                            .put("sentCount", sentCount)
                            .put("failedCount", failedCount)
                            .put("skippedCount", skippedCount)
                            .put("photosAttachedCount", photosAttachedCount)
                            .put("totalReportsInBatch", totalReportsInBatch)
                            .put("authFailed", authFailed)
                            .put("sentRecipients", sentRecipientsJson)
                            .put("errors", errorEntries)
                            .put("error", firstError),
                        allowedCorsOrigin,
                        isTls
                    )
                }

                method == "GET" && rawPath == "/api/technicians" -> {
                    val techs = runBlocking {
                        database.technicianDao().getAllTechniciansDirect().filter { it.isActive }
                    }
                    val arr = JSONArray()
                    for (t in techs) {
                        arr.put(JSONObject().apply {
                            put("id", t.id)
                            put("name", t.name)
                            put("phone", t.phone)
                            put("email", t.email)
                            put("truckNumber", t.truckNumber)
                            put("assignedDays", t.assignedDays)
                            put("isLead", t.isLead)
                            put("isActive", t.isActive)
                            put("pin", "") // never expose PIN
                        })
                    }
                    sendJson(output, 200, JSONObject().put("ok", true).put("technicians", arr), allowedCorsOrigin, isTls)
                }

                method == "GET" && rawPath == "/api/settings" -> {
                    val stripe = runBlocking { database.stripeConfigDao().getConfigDirect() }
                    sendJson(output, 200, JSONObject().apply {
                        put("ok", true)
                        put("companyName", stripe?.companyName ?: "Rainbow Pools")
                        put("companyEmail", stripe?.companyEmail ?: "service@rainbowpools.com")
                        put("companyPhone", stripe?.companyPhone ?: "(555) 438-7665")
                        put("autoInvoicingEnabled", stripe?.autoInvoicingEnabled ?: true)
                    }, allowedCorsOrigin, isTls)
                }

                method == "GET" && rawPath == "/api/billing" -> {
                    val stripe = runBlocking { database.stripeConfigDao().getConfigDirect() }
                    sendJson(output, 200, JSONObject().apply {
                        put("ok", true)
                        put("isConnected", stripe?.isConnected ?: false)
                        put("isLiveMode", stripe?.isLiveMode ?: false)
                        put("stripeAccountId", stripe?.stripeAccountId ?: "")
                        put("publishableKey", stripe?.publishableKey ?: "")
                    }, allowedCorsOrigin, isTls)
                }

                method == "GET" && rawPath == "/api/export" -> {
                    val rawCompact = runBlocking {
                        BackupManager.buildSnapshotJson(context, database, bumpRevision = false).toString()
                    }
                    val jsonBytes = rawCompact.toByteArray(StandardCharsets.UTF_8)
                    sendResponse(output, 200, "OK", "application/json; charset=utf-8", jsonBytes, allowedCorsOrigin, isTls = isTls)
                }

                method == "DELETE" -> {
                    sendJson(output, 200, JSONObject().put("ok", true).put("message", "Deleted"), allowedCorsOrigin, isTls)
                }

                rawPath.startsWith("/api/tech/academy/") -> {
                    val bodyText = if (method == "POST" && contentLength > 0) {
                        String(readExactBytes(input, contentLength), StandardCharsets.UTF_8)
                    } else ""
                    val callerTechId = fieldSession?.technicianId ?: "web_admin"
                    val callerTechName = fieldSession?.technicianName ?: "Web Admin"
                    val resp = LocalWebAdminEnterpriseOpsHandler.handleTechAcademyRequest(
                        context = context,
                        database = database,
                        repository = repository,
                        method = method,
                        rawPath = rawPath,
                        bodyText = bodyText,
                        callerTechnicianId = callerTechId,
                        callerTechnicianName = callerTechName,
                        callerIsAdmin = callerIsAdmin
                    )
                    if (resp != null) {
                        sendResponse(
                            output = output,
                            status = resp.status,
                            reason = if (resp.status == 200) "OK" else "Error",
                            contentType = resp.contentType,
                            body = resp.body.toByteArray(StandardCharsets.UTF_8),
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = resp.extraHeaders,
                            isTls = isTls
                        )
                    } else {
                        sendJson(output, 404, JSONObject().put("ok", false).put("error", "Technician Academy endpoint not found"), allowedCorsOrigin, isTls)
                    }
                }

                rawPath.startsWith("/api/admin/") -> {
                    val bodyText = if (method == "POST" && contentLength > 0) {
                        String(readExactBytes(input, contentLength), StandardCharsets.UTF_8)
                    } else ""
                    val resp = LocalWebAdminEnterpriseHandler.handle(
                        context = context,
                        database = database,
                        repository = repository,
                        serverState = _state.value,
                        method = method,
                        rawPath = rawPath,
                        bodyText = bodyText,
                        invalidateSnapshotCache = { apiSnapshotCache.clear() },
                        rotateLanSecurityToken = { rotateSecurityToken() }
                    )
                    if (resp != null) {
                        sendResponse(
                            output = output,
                            status = resp.status,
                            reason = if (resp.status == 200) "OK" else "Error",
                            contentType = resp.contentType,
                            body = resp.body.toByteArray(StandardCharsets.UTF_8),
                            allowedOrigin = allowedCorsOrigin,
                            extraHeaders = resp.extraHeaders,
                            isTls = isTls
                        )
                    } else {
                        sendJson(output, 404, JSONObject().put("ok", false).put("error", "Admin endpoint not found"), allowedCorsOrigin, isTls)
                    }
                }

                else -> {
                    sendJson(output, 404, JSONObject().put("error", "Not found"), allowedCorsOrigin, isTls)
                }
            }
        } catch (e: SSLHandshakeException) {
            // Expected when a browser inspects the local certificate before trusting RainbowPools-Local-CA.crt
            Log.d(TAG, "TLS handshake did not complete: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "HTTP client handling error: ${e.message}")
            if (!isTls) {
                runCatching {
                    sendJson(socket.getOutputStream(), 500, JSONObject().put("error", "Internal server error"))
                }
            }
        } finally {
            runCatching { socket.getOutputStream().flush() }
            if (!isTls) {
                runCatching { socket.shutdownOutput() }
            }
            runCatching { socket.close() }
        }
    }

    private fun readWebAsset(assetPath: String): ByteArray? = try {
        context.assets.open(assetPath).use { it.readBytes() }
    } catch (e: Exception) {
        Log.e(TAG, "Missing asset $assetPath: ${e.message}")
        null
    }

    private fun gzipBytes(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(minOf(raw.size, 65_536))
        GZIPOutputStream(baos).use { gz -> gz.write(raw) }
        return baos.toByteArray()
    }

    private fun computeWeakEtag(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "\"$hex\""
    }

    private fun getCachedWebAsset(assetPath: String): CachedWebAsset? {
        webAssetCache[assetPath]?.let { return it }
        val raw = readWebAsset(assetPath) ?: return null
        val cached = CachedWebAsset(
            rawBytes = raw,
            gzipBytes = if (raw.size >= GZIP_MIN_BYTES) gzipBytes(raw) else raw,
            etag = computeWeakEtag(raw)
        )
        webAssetCache.putIfAbsent(assetPath, cached)
        return webAssetCache[assetPath] ?: cached
    }

    private fun serveCachedWebAsset(
        output: OutputStream,
        assetPath: String,
        contentType: String,
        allowedOrigin: String?,
        extraHeaders: Map<String, String>,
        acceptsGzip: Boolean,
        ifNoneMatch: String?,
        isTls: Boolean,
        missingJsonError: String? = null
    ) {
        val asset = getCachedWebAsset(assetPath)
        if (asset == null) {
            if (missingJsonError != null) {
                sendJson(output, 404, JSONObject().put("error", missingJsonError), allowedOrigin, isTls)
            } else {
                sendResponse(output, 404, "Not Found", "text/plain", ByteArray(0), isTls = isTls)
            }
            return
        }
        val headersWithEtag = LinkedHashMap<String, String>(extraHeaders).apply {
            put("ETag", asset.etag)
        }
        val cleanInm = ifNoneMatch?.trim()?.removePrefix("W/")?.trim()
        if (!cleanInm.isNullOrEmpty() && (cleanInm == asset.etag || cleanInm == "*")) {
            sendResponse(
                output = output,
                status = 304,
                reason = "Not Modified",
                contentType = contentType,
                body = ByteArray(0),
                allowedOrigin = allowedOrigin,
                extraHeaders = headersWithEtag,
                isTls = isTls
            )
            return
        }
        val useGzip = acceptsGzip && asset.rawBytes.size >= GZIP_MIN_BYTES && asset.gzipBytes !== asset.rawBytes
        if (useGzip) {
            headersWithEtag["Content-Encoding"] = "gzip"
            headersWithEtag["Vary"] = "Accept-Encoding"
        }
        sendResponse(
            output = output,
            status = 200,
            reason = "OK",
            contentType = contentType,
            body = if (useGzip) asset.gzipBytes else asset.rawBytes,
            allowedOrigin = allowedOrigin,
            extraHeaders = headersWithEtag,
            isTls = isTls
        )
    }

    private fun resolveWorkOrderStatusStats(raw: String?): CachedWoStats {
        val prev = cachedWoStats
        if (prev != null && prev.raw == raw) return prev
        val parsed = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(raw)
        val summary = com.example.data.model.WorkOrder.computeSummary(parsed)
        val next = CachedWoStats(
            raw = raw,
            totalCount = summary.totalCount,
            openAndScheduledCount = summary.openAndScheduledCount,
            activeWorkCount = summary.activeWorkCount
        )
        cachedWoStats = next
        return next
    }

    private fun resolveRouteNotesStatusStats(raw: String?): CachedRouteNotesStats {
        val prev = cachedRouteNotesStats
        if (prev != null && prev.raw == raw) return prev
        val parsed = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(raw)
        val next = CachedRouteNotesStats(
            raw = raw,
            totalCount = parsed.size,
            activeCount = parsed.count { !it.isResolved }
        )
        cachedRouteNotesStats = next
        return next
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        while (buffer.size() < 16_384) {
            val b = input.read()
            if (b == -1) return if (buffer.size() == 0) null else buffer.toByteArray()
            buffer.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        return buffer.toByteArray()
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) result else result.copyOf(offset)
    }

    private fun sendJson(
        output: OutputStream,
        status: Int,
        obj: JSONObject,
        allowedOrigin: String? = null,
        isTls: Boolean = false
    ) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            500 -> "Internal Server Error"
            else -> "Error"
        }
        sendResponse(
            output = output,
            status = status,
            reason = reason,
            contentType = "application/json; charset=utf-8",
            body = obj.toString().toByteArray(StandardCharsets.UTF_8),
            allowedOrigin = allowedOrigin,
            isTls = isTls
        )
    }

    private fun sendResponse(
        output: OutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        allowedOrigin: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        isTls: Boolean = false
    ) {
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            if (!allowedOrigin.isNullOrBlank()) {
                append("Access-Control-Allow-Origin: $allowedOrigin\r\n")
                if (extraHeaders.keys.none { it.equals("Vary", ignoreCase = true) }) {
                    append("Vary: Origin\r\n")
                }
                append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Content-Type, Authorization, X-RP-Local-Token\r\n")
            }
            for ((k, v) in extraHeaders) {
                val safeKey = k.replace("\r", "").replace("\n", "")
                val safeVal = if (safeKey.equals("Vary", ignoreCase = true) && !allowedOrigin.isNullOrBlank() && !v.contains("Origin", ignoreCase = true)) {
                    "$v, Origin"
                } else {
                    v
                }
                append("$safeKey: ${safeVal.replace("\r", "").replace("\n", "")}\r\n")
            }
            if (isTls) {
                append("X-RainbowPools-TLS: active\r\n")
            }
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("X-Frame-Options: SAMEORIGIN\r\n")
            append("X-Permitted-Cross-Domain-Policies: none\r\n")
            append("Permissions-Policy: camera=(), microphone=(), payment=()\r\n")
            if (extraHeaders.keys.none { it.equals("Cache-Control", ignoreCase = true) }) {
                append("Cache-Control: no-store\r\n")
            }
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        if (body.isEmpty()) {
            output.write(headers)
        } else if (body.size <= 32_768) {
            val combined = ByteArray(headers.size + body.size)
            System.arraycopy(headers, 0, combined, 0, headers.size)
            System.arraycopy(body, 0, combined, headers.size, body.size)
            output.write(combined)
        } else {
            output.write(headers)
            var offset = 0
            val chunkSize = 65_536
            while (offset < body.size) {
                val len = minOf(chunkSize, body.size - offset)
                output.write(body, offset, len)
                offset += len
            }
        }
        output.flush()
    }

    private fun extractSecurityToken(authHeader: String?, localTokenHeader: String?): String? {
        val direct = localTokenHeader?.trim()?.takeIf { it.isNotEmpty() }
        if (direct != null) return direct
        val auth = authHeader?.trim().orEmpty()
        if (auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    private fun isAuthorizedForProtectedApi(
        remoteAddr: InetAddress?,
        providedToken: String?,
        tokenValid: Boolean
    ): Boolean {
        if (providedToken != null) {
            return tokenValid
        }
        val isLoopback = remoteAddr?.isLoopbackAddress == true
        if (isLoopback && !strictLoopbackToken) {
            return true
        }
        if (!sslManager.isTokenRequiredOnLan() && !strictLoopbackToken) {
            return true
        }
        return false
    }

    private fun recordAuthFailure(clientKey: String) {
        val now = System.currentTimeMillis()
        if (authAttempts.size >= MAX_AUTH_ATTEMPT_IPS) {
            val staleCutoff = now - AUTH_ATTEMPT_IDLE_TTL_MS
            authAttempts.entries.removeIf { it.value.lastSeenMs < staleCutoff && now >= it.value.lockoutUntilMs }
            if (authAttempts.size >= MAX_AUTH_ATTEMPT_IPS) {
                val oldestKey = authAttempts.entries.minByOrNull { it.value.lastSeenMs }?.key
                if (oldestKey != null) authAttempts.remove(oldestKey)
            }
        }
        val attempt = authAttempts.computeIfAbsent(clientKey) { AuthAttemptState(lastSeenMs = now) }
        synchronized(attempt) {
            attempt.lastSeenMs = now
            attempt.failures += 1
            if (attempt.failures >= 3) {
                attempt.lockoutUntilMs = now + 30_000L
                attempt.failures = 0
            }
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun getValidFieldTechSession(token: String?): FieldTechSession? {
        if (token.isNullOrBlank()) return null
        val session = fieldTechSessions[token] ?: return null
        val activeTenant = repository.activeTenantId.value
        if (session.tenantId != activeTenant) {
            return null
        }
        if (System.currentTimeMillis() - session.createdAtMs > FIELD_SESSION_TTL_MS) {
            fieldTechSessions.remove(token, session)
            return null
        }
        return session
    }

    internal fun expireFieldTechSessionForTest(token: String) {
        val existing = fieldTechSessions[token] ?: return
        fieldTechSessions[token] = existing.copy(
            createdAtMs = System.currentTimeMillis() - FIELD_SESSION_TTL_MS - 60_000L
        )
    }

    internal fun createFieldTechSessionForTest(
        technicianId: String,
        technicianName: String,
        tenantId: String = repository.activeTenantId.value
    ): String = createFieldTechSession(technicianId, technicianName, tenantId).token

    internal fun isFieldTechSessionValidForTest(token: String?): Boolean =
        getValidFieldTechSession(token) != null

    private fun createFieldTechSession(
        technicianId: String,
        technicianName: String,
        tenantId: String = repository.activeTenantId.value
    ): FieldTechSession {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        val token = "rp_tech_$hex"
        val now = System.currentTimeMillis()
        val session = FieldTechSession(
            token = token,
            technicianId = technicianId,
            technicianName = technicianName,
            tenantId = tenantId,
            role = com.example.data.model.TenantRole.FIELD_TECHNICIAN.name,
            createdAtMs = now
        )
        // Evict stale field sessions older than 24h and cap active sessions to keep memory bounded
        val cutoff = now - FIELD_SESSION_TTL_MS
        fieldTechSessions.entries.removeIf { it.value.createdAtMs < cutoff }
        while (fieldTechSessions.size >= MAX_FIELD_SESSIONS) {
            val oldestKey = fieldTechSessions.entries.minByOrNull { it.value.createdAtMs }?.key ?: break
            fieldTechSessions.remove(oldestKey)
        }
        fieldTechSessions[token] = session
        return session
    }

    private fun normalizeOperatorKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }

    private fun findMatchingTechnician(
        techs: List<com.example.data.model.Technician>,
        normalizedQuery: String
    ): com.example.data.model.Technician? {
        if (normalizedQuery.isEmpty()) return null
        // 1. Exact name or email match
        techs.firstOrNull {
            normalizeOperatorKey(it.name) == normalizedQuery ||
                normalizeOperatorKey(it.email) == normalizedQuery
        }?.let { return it }

        // 2. Unique first-name match (e.g. "alex" -> "Alex Martinez")
        val firstNameMatches = techs.filter {
            val first = normalizeOperatorKey(it.name).substringBefore(" ")
            first.isNotEmpty() && first == normalizedQuery
        }
        if (firstNameMatches.size == 1) return firstNameMatches.first()

        // 3. Fuzzy typo match on full name (e.g. "alex martiniez" -> "Alex Martinez") so typos never escalate to admin
        if (normalizedQuery.length >= 4) {
            var bestTech: com.example.data.model.Technician? = null
            var bestDist = Int.MAX_VALUE
            for (t in techs) {
                val cand = normalizeOperatorKey(t.name)
                if (cand.isEmpty()) continue
                val dist = levenshteinDistance(normalizedQuery, cand)
                val maxAllowed = if (cand.length >= 8) 2 else 1
                if (dist <= maxAllowed && dist < bestDist) {
                    bestDist = dist
                    bestTech = t
                }
            }
            if (bestTech != null) return bestTech
        }
        return null
    }

    private fun verifyPinOnDevice(operatorQuery: String, enteredPin: String): VerifiedOperator? {
        val cleanPin = enteredPin.trim()
        if (cleanPin.isEmpty()) return null
        return runBlocking {
            val stripe = database.stripeConfigDao().getConfigDirect()
            val techs = database.technicianDao().getAllTechniciansDirect().filter { it.isActive }
            val rawMaster = stripe?.masterPin?.trim()?.takeIf { it.isNotEmpty() } ?: "1234"
            val primaryLead = techs.firstOrNull { it.isLead && it.id == "tech_001" } ?: techs.firstOrNull { it.isLead }
            val leadPin = primaryLead?.pin?.trim().orEmpty()
            val effectiveMaster = if (!com.example.util.CredentialHasher.verifyPin("1234", rawMaster)) {
                rawMaster
            } else if (leadPin.isNotEmpty() && !com.example.util.CredentialHasher.verifyPin("1234", leadPin)) {
                leadPin
            } else {
                rawMaster
            }

            val q = normalizeOperatorKey(operatorQuery)
            val isExplicitAdminOrManagerQuery =
                q == "master admin" || q == "admin" || q == "manager" || q == "lead admin" || q == "admin / manager"

            if (q.isEmpty() || isExplicitAdminOrManagerQuery) {
                if (com.example.util.CredentialHasher.verifyPin(cleanPin, effectiveMaster)) {
                    if (stripe != null && !com.example.util.CredentialHasher.isHashed(stripe.masterPin)) {
                        val hashed = com.example.util.CredentialHasher.hashPin(cleanPin)
                        database.stripeConfigDao().insertConfig(stripe.copy(masterPin = hashed, lastModified = System.currentTimeMillis()))
                    }
                    return@runBlocking VerifiedOperator(
                        operatorName = primaryLead?.name ?: "Master Admin",
                        isAdmin = true,
                        technicianId = primaryLead?.id ?: "",
                        roleLabel = "Admin / Manager"
                    )
                }
                val matchedLead = techs.firstOrNull {
                    it.isLead && it.pin.trim().isNotEmpty() &&
                        com.example.util.CredentialHasher.verifyPin(cleanPin, it.pin) &&
                        (com.example.util.CredentialHasher.verifyPin("1234", rawMaster) || com.example.util.CredentialHasher.verifyPin(cleanPin, rawMaster))
                }
                if (matchedLead != null) {
                    if (!com.example.util.CredentialHasher.isHashed(matchedLead.pin)) {
                        val hashed = com.example.util.CredentialHasher.hashPin(cleanPin)
                        database.technicianDao().insertTechnician(matchedLead.copy(pin = hashed, lastModified = System.currentTimeMillis()))
                    }
                    return@runBlocking VerifiedOperator(
                        operatorName = matchedLead.name,
                        isAdmin = true,
                        technicianId = matchedLead.id,
                        roleLabel = "Admin / Manager"
                    )
                }
                // If operator field was left blank, allow matching a non-lead technician strictly as Field Technician
                if (q.isEmpty()) {
                    val matchedRegular = techs.firstOrNull {
                        !it.isLead && it.pin.trim().isNotEmpty() && com.example.util.CredentialHasher.verifyPin(cleanPin, it.pin)
                    }
                    if (matchedRegular != null) {
                        if (!com.example.util.CredentialHasher.isHashed(matchedRegular.pin)) {
                            val hashed = com.example.util.CredentialHasher.hashPin(cleanPin)
                            database.technicianDao().insertTechnician(matchedRegular.copy(pin = hashed, lastModified = System.currentTimeMillis()))
                        }
                        return@runBlocking VerifiedOperator(
                            operatorName = matchedRegular.name,
                            isAdmin = false,
                            technicianId = matchedRegular.id,
                            roleLabel = "Field Technician"
                        )
                    }
                }
                return@runBlocking null
            }

            val matchedTech = findMatchingTechnician(techs, q)
            if (matchedTech != null) {
                if (matchedTech.isLead) {
                    val ownPin = matchedTech.pin.trim()
                    val ownPinIsCustom = ownPin.isNotEmpty() && !com.example.util.CredentialHasher.verifyPin("1234", ownPin)
                    val expectedLeadPin = if (!com.example.util.CredentialHasher.verifyPin("1234", rawMaster)) rawMaster else ownPin.ifEmpty { rawMaster }
                    if (com.example.util.CredentialHasher.verifyPin(cleanPin, expectedLeadPin) ||
                        com.example.util.CredentialHasher.verifyPin(cleanPin, effectiveMaster) ||
                        (ownPinIsCustom && com.example.util.CredentialHasher.verifyPin(cleanPin, ownPin))
                    ) {
                        if (!com.example.util.CredentialHasher.isHashed(matchedTech.pin)) {
                            val hashed = com.example.util.CredentialHasher.hashPin(cleanPin)
                            database.technicianDao().insertTechnician(matchedTech.copy(pin = hashed, lastModified = System.currentTimeMillis()))
                        }
                        return@runBlocking VerifiedOperator(
                            operatorName = matchedTech.name,
                            isAdmin = true,
                            technicianId = matchedTech.id,
                            roleLabel = "Admin / Manager"
                        )
                    }
                    return@runBlocking null
                } else {
                    // Regular cleaning technician: verify ONLY against their own PIN and NEVER grant Admin access
                    val ownPin = matchedTech.pin.trim()
                    if (ownPin.isNotEmpty() && com.example.util.CredentialHasher.verifyPin(cleanPin, ownPin)) {
                        if (!com.example.util.CredentialHasher.isHashed(matchedTech.pin)) {
                            val hashed = com.example.util.CredentialHasher.hashPin(cleanPin)
                            database.technicianDao().insertTechnician(matchedTech.copy(pin = hashed, lastModified = System.currentTimeMillis()))
                        }
                        return@runBlocking VerifiedOperator(
                            operatorName = matchedTech.name,
                            isAdmin = false,
                            technicianId = matchedTech.id,
                            roleLabel = "Field Technician"
                        )
                    }
                    return@runBlocking null
                }
            }

            // Unrecognized non-admin operator name MUST fail closed — never fall through to Master Admin PIN!
            null
        }
    }

    private fun scopeBackupForFieldTech(rawJson: String, session: FieldTechSession): String {
        return try {
            val root = JSONObject(rawJson)
            val techNameNorm = normalizeOperatorKey(session.technicianName)

            val allCusts = root.optJSONArray("customers") ?: JSONArray()
            val allowedCusts = JSONArray()
            val allowedCustIds = mutableSetOf<String>()
            for (i in 0 until allCusts.length()) {
                val c = allCusts.optJSONObject(i) ?: continue
                val assigned = normalizeOperatorKey(c.optString("assignedTechnician", ""))
                val active = c.optBoolean("isActive", true)
                if (active && assigned == techNameNorm) {
                    val safeCust = JSONObject(c.toString())
                    safeCust.put("monthlyRate", 0.0)
                    allowedCusts.put(safeCust)
                    val cid = c.optString("id", "").trim()
                    if (cid.isNotEmpty()) allowedCustIds.add(cid)
                }
            }
            root.put("customers", allowedCusts)

            // Filter route_stops to assigned customers
            val allStops = root.optJSONArray("route_stops") ?: JSONArray()
            val scopedStops = JSONArray()
            for (i in 0 until allStops.length()) {
                val st = allStops.optJSONObject(i) ?: continue
                if (allowedCustIds.contains(st.optString("customerId", "").trim())) {
                    scopedStops.put(st)
                }
            }
            root.put("route_stops", scopedStops)

            // Filter reports, service_reports, and water_chemistry_readings to assigned customers or self-logged
            for (repKey in listOf("reports", "service_reports", "water_chemistry_readings")) {
                val arr = root.optJSONArray(repKey) ?: JSONArray()
                val scoped = JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val cid = obj.optString("customerId", "").trim()
                    val tName = normalizeOperatorKey(obj.optString("technicianName", ""))
                    if (allowedCustIds.contains(cid) || tName == techNameNorm) {
                        scoped.put(obj)
                    }
                }
                root.put(repKey, scoped)
            }

            // Filter work_orders to assigned technician or assigned customers (hide billing estimates)
            val allWos = root.optJSONArray("work_orders") ?: JSONArray()
            val scopedWos = JSONArray()
            for (i in 0 until allWos.length()) {
                val wo = allWos.optJSONObject(i) ?: continue
                val assigned = normalizeOperatorKey(wo.optString("assignedTechnician", ""))
                val cid = wo.optString("customerId", "").trim()
                if (assigned == techNameNorm || allowedCustIds.contains(cid)) {
                    val safeWo = JSONObject(wo.toString())
                    safeWo.put("estimate", 0.0)
                    safeWo.remove("estimateBreakdown")
                    safeWo.remove("estimatedRevenue")
                    safeWo.remove("estimatedTotalCost")
                    safeWo.remove("actualBilledRevenue")
                    safeWo.remove("actualTotalCost")
                    safeWo.remove("profitMargin")
                    safeWo.remove("totalAmount")
                    safeWo.remove("laborCost")
                    safeWo.remove("partsCost")
                    scopedWos.put(safeWo)
                }
            }
            root.put("work_orders", scopedWos)

            // Filter route_notes to self or dispatch updates
            val allNotes = root.optJSONArray("route_notes") ?: JSONArray()
            val scopedNotes = JSONArray()
            for (i in 0 until allNotes.length()) {
                val n = allNotes.optJSONObject(i) ?: continue
                val author = normalizeOperatorKey(n.optString("technicianName", ""))
                if (author == techNameNorm || author.contains("dispatch") || author.contains("admin")) {
                    scopedNotes.put(n)
                }
            }
            root.put("route_notes", scopedNotes)

            // Strictly strip ALL financial invoices
            root.put("invoices", JSONArray())

            // Return ONLY the logged-in technician's own sanitized record (never other techs' PINs or contacts)
            val allTechs = root.optJSONArray("technicians") ?: JSONArray()
            val selfTechs = JSONArray()
            for (i in 0 until allTechs.length()) {
                val t = allTechs.optJSONObject(i) ?: continue
                val tid = t.optString("id", "").trim()
                val tName = normalizeOperatorKey(t.optString("name", ""))
                if ((session.technicianId.isNotEmpty() && tid == session.technicianId) || tName == techNameNorm) {
                    val safeTech = JSONObject(t.toString())
                    safeTech.put("pin", "")
                    safeTech.put("isLead", false)
                    selfTechs.put(safeTech)
                    break
                }
            }
            root.put("technicians", selfTechs)

            // Scrub stripe_config down to non-sensitive company branding only
            val cfg = root.optJSONObject("stripe_config")
            if (cfg != null) {
                val safeCfg = JSONObject().apply {
                    put("companyName", cfg.optString("companyName", "Rainbow Pools Unlimited LLC"))
                    put("companyPhone", cfg.optString("companyPhone", "(813) 701-4485"))
                    put("companyAddress", cfg.optString("companyAddress", ""))
                }
                root.put("stripe_config", safeCfg)
            }

            root.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Error scoping backup for field tech: ${e.message}")
            JSONObject()
                .put("version", 2)
                .put("customers", JSONArray())
                .put("invoices", JSONArray())
                .put("technicians", JSONArray())
                .toString()
        }
    }

    private suspend fun applyFieldTechScopedSync(rootJson: JSONObject, session: FieldTechSession): Boolean {
        val techNameNorm = normalizeOperatorKey(session.technicianName)
        val allowedCustIds = database.customerDao().getAllCustomersDirect()
            .filter { it.isActive && normalizeOperatorKey(it.assignedTechnician) == techNameNorm }
            .map { it.id }
            .toSet()

        // Build a restricted payload with ONLY field-safe collections (no customers, invoices, technicians, stripe_config, company_parameters, or admin deletes)
        val safePayload = JSONObject().apply {
            put("version", rootJson.optInt("version", 2))
            put("isLiveWifiPush", true)
        }

        // 1. Scoped route_stops (only for assigned customers)
        rootJson.optJSONArray("route_stops")?.let { stopsArr ->
            val filtered = JSONArray()
            for (i in 0 until stopsArr.length()) {
                val st = stopsArr.optJSONObject(i) ?: continue
                if (allowedCustIds.contains(st.optString("customerId", "").trim())) {
                    filtered.put(st)
                }
            }
            if (filtered.length() > 0) safePayload.put("route_stops", filtered)
        }

        // 2. Scoped reports, service_reports & water_chemistry_readings (only for assigned customers)
        for (repKey in listOf("reports", "service_reports", "water_chemistry_readings")) {
            rootJson.optJSONArray(repKey)?.let { arr ->
                val filtered = JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (allowedCustIds.contains(obj.optString("customerId", "").trim())) {
                        val copy = JSONObject(obj.toString())
                        if (copy.optString("technicianName", "").isBlank()) {
                            copy.put("technicianName", session.technicianName)
                        }
                        filtered.put(copy)
                    }
                }
                if (filtered.length() > 0) safePayload.put(repKey, filtered)
            }
        }

        // 3. Existing chemical stock quantity adjustments only (cannot add or delete chemicals)
        val existingChemIds = database.chemicalDao().getAllChemicalsList().map { it.id }.toSet()
        rootJson.optJSONArray("chemicals")?.let { chemsArr ->
            val filtered = JSONArray()
            for (i in 0 until chemsArr.length()) {
                val ch = chemsArr.optJSONObject(i) ?: continue
                if (existingChemIds.contains(ch.optString("id", "").trim())) {
                    filtered.put(ch)
                }
            }
            if (filtered.length() > 0) safePayload.put("chemicals", filtered)
        }

        var changed = false
        if (safePayload.has("route_stops") || safePayload.has("reports") ||
            safePayload.has("service_reports") || safePayload.has("water_chemistry_readings") ||
            safePayload.has("chemicals")
        ) {
            changed = repository.applyJsonFromDesktop(safePayload) || changed
        }

        // 4. Merge assigned work_orders (preserve existing estimate & other techs' work orders)
        rootJson.optJSONArray("work_orders")?.let { incomingWos ->
            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            val existingList = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(
                companyPrefs.getString("desktop_work_orders", null)
            ).toMutableList()
            var woMutated = false
            for (i in 0 until incomingWos.length()) {
                val obj = incomingWos.optJSONObject(i) ?: continue
                val parsed = runCatching { com.example.data.model.WorkOrderJsonCodec.fromJsonObject(obj) }.getOrNull() ?: continue
                val idx = existingList.indexOfFirst { it.id == parsed.id }
                if (idx >= 0) {
                    val existing = existingList[idx]
                    val belongsToTech = normalizeOperatorKey(existing.assignedTechnician) == techNameNorm ||
                        allowedCustIds.contains(existing.customerId)
                    if (belongsToTech && parsed.lastModified >= existing.lastModified) {
                        // Field tech can update status (except BILLED), notes, and repair service report — never alter estimate or reassign
                        val safeStatus = if (parsed.status.equals("BILLED", ignoreCase = true) && !existing.status.equals("BILLED", ignoreCase = true)) {
                            existing.status
                        } else {
                            parsed.status
                        }
                        existingList[idx] = existing.copy(
                            status = safeStatus,
                            notes = parsed.notes,
                            serviceReport = parsed.serviceReport ?: existing.serviceReport,
                            lastModified = parsed.lastModified
                        )
                        woMutated = true
                    }
                }
            }
            if (woMutated) {
                repository.saveWorkOrdersList(existingList)
                changed = true
            }
        }

        // 5. Merge route_notes authored by this Field Tech without touching dispatch or other techs' notes
        rootJson.optJSONArray("route_notes")?.let { incomingNotes ->
            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            val existingNotes = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                companyPrefs.getString("desktop_route_notes", null)
            ).toMutableList()
            var notesMutated = false
            for (i in 0 until incomingNotes.length()) {
                val obj = incomingNotes.optJSONObject(i) ?: continue
                val parsed = runCatching { com.example.data.model.RouteStatusNoteJsonCodec.fromJsonObject(obj) }.getOrNull() ?: continue
                val existingIdx = existingNotes.indexOfFirst { it.id == parsed.id }
                if (existingIdx >= 0) {
                    val existing = existingNotes[existingIdx]
                    if (normalizeOperatorKey(existing.technicianName) == techNameNorm && parsed.lastModified >= existing.lastModified) {
                        existingNotes[existingIdx] = existing.copy(
                            isResolved = parsed.isResolved,
                            message = parsed.message.take(600),
                            statusTag = parsed.statusTag,
                            lastModified = parsed.lastModified
                        )
                        notesMutated = true
                    }
                } else {
                    existingNotes.add(
                        0,
                        parsed.copy(
                            technicianName = session.technicianName,
                            source = "web_field_tech"
                        )
                    )
                    notesMutated = true
                }
            }
            if (notesMutated) {
                repository.saveRouteNotesList(existingNotes)
                changed = true
            }
        }

        if (changed) BackupManager.bumpRevision(context)
        return changed
    }

    private fun isAllowedLocalNetworkAddress(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress) return true
        if (addr is Inet4Address) {
            val bytes = addr.address
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // Allow carrier-grade NAT / local hotspot subnet 100.64.0.0/10
            if (b0 == 100 && b1 in 64..127) return true
        }
        return false
    }

    private fun isCrossOriginRequest(originHeader: String?, hostHeader: String?, secFetchSite: String?): Boolean {
        if (secFetchSite == "cross-site") return true
        val origin = originHeader?.trim() ?: return false
        if (origin.isEmpty() || origin.equals("null", ignoreCase = true)) return true
        return validateBrowserOrigin(origin, hostHeader, secFetchSite) == null
    }

    private fun validateBrowserOrigin(originHeader: String?, hostHeader: String?, secFetchSite: String?): String? {
        if (secFetchSite == "cross-site") return null
        val origin = originHeader?.trim() ?: return null
        if (origin.isEmpty() || origin.equals("null", ignoreCase = true)) return null
        val host = hostHeader?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val normalizedOrigin = origin.lowercase()
        val expectedHttp = "http://$host"
        val expectedHttps = "https://$host"
        return if (normalizedOrigin == expectedHttp || normalizedOrigin == expectedHttps) {
            origin.replace("\r", "").replace("\n", "")
        } else {
            null
        }
    }

    private fun redactSensitiveBackupFields(rawJson: String): String {
        return try {
            val root = JSONObject(rawJson)
            root.optJSONObject("stripe_config")?.put("secretKey", "")
            root.toString()
        } catch (_: Exception) {
            rawJson
        }
    }

    /**
     * Resolves active Wi-Fi or Ethernet LAN IPv4 addresses ONLY — never cellular (rmnet/pdp/ccmni)
     * and never loopback (127.0.0.1). Uses ConnectivityManager first for live OS transport accuracy,
     * with a strict Wi-Fi/hotspot interface fallback for local tethering.
     */
    fun resolveWifiIpv4Addresses(): List<String> {
        val cmIps = resolveWifiIpsFromConnectivityManager()
        if (cmIps.isNotEmpty()) return cmIps
        return resolveWifiIpsFromNetworkInterfaces()
    }

    private fun resolveWifiIpsFromConnectivityManager(): List<String> {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return emptyList()
            val results = mutableListOf<String>()
            @Suppress("DEPRECATION")
            val networks = cm.allNetworks
            for (net in networks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                val isLanTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                if (!isLanTransport) continue
                val linkProps = cm.getLinkProperties(net) ?: continue
                for (linkAddr in linkProps.linkAddresses) {
                    val addr = linkAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        addr.hostAddress?.takeIf { it.isNotBlank() }?.let { results.add(it) }
                    }
                }
            }
            results.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveWifiIpsFromNetworkInterfaces(): List<String> {
        return try {
            val candidates = mutableListOf<Pair<Int, String>>()
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                val isWifiOrLan = name.startsWith("wlan") ||
                    name.startsWith("wifi") ||
                    name.startsWith("ap") ||
                    name.startsWith("swlan") ||
                    name.startsWith("eth")
                if (!isWifiOrLan) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        val priority = if (addr.isSiteLocalAddress) 1 else 2
                        candidates.add(priority to host)
                    }
                }
            }
            candidates.sortedBy { it.first }.map { it.second }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveAllLocalIpv4Addresses(): List<String> {
        val wifiIps = resolveWifiIpv4Addresses()
        return if (wifiIps.isNotEmpty()) wifiIps else listOf("127.0.0.1")
    }

    private fun resolveLocalIpv4Address(): String {
        return resolveWifiIpv4Addresses().firstOrNull() ?: "127.0.0.1"
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    companion object {
        private const val MAX_BODY_BYTES = 10 * 1024 * 1024
        private const val MAX_BULK_RECIPIENTS = 500
        private const val FIELD_SESSION_TTL_MS = 12L * 60L * 60L * 1000L
        private const val MAX_FIELD_SESSIONS = 64
        private const val MAX_AUTH_ATTEMPT_IPS = 256
        private const val AUTH_ATTEMPT_IDLE_TTL_MS = 15L * 60L * 1000L
        private const val GZIP_MIN_BYTES = 1024

        fun shareStandaloneAdminHtml(context: Context) {
            val outFile = File(context.cacheDir, "index.html")
            context.assets.open("webadmin/index.html").use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            val fileUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, fileUri)
                putExtra(Intent.EXTRA_SUBJECT, "Rainbow Pools Desktop Admin Website (index.html)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Save this file as index.html on your desktop (double-click to open offline, or drop it into Netlify Drop / Cloudflare Pages)."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Save or Share Rainbow Pools Website (HTML)")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }

        fun buildHostedDeployZipBytes(context: Context): ByteArray {
            val out = ByteArrayOutputStream()
            val webAssets = listOf(
                "index.html",
                "leaflet.css",
                "leaflet.js",
                "sw.js",
                "manifest.webmanifest",
                "icon.svg"
            )
            val firebaseJson = """
{
  "hosting": {
    "public": "public",
    "ignore": ["firebase.json", "**/.*", "**/node_modules/**"],
    "headers": [
      {
        "source": "**/*.@(js|css|svg|png|jpg|webp|woff2)",
        "headers": [{ "key": "Cache-Control", "value": "public, max-age=86400" }]
      },
      {
        "source": "/index.html",
        "headers": [
          { "key": "Cache-Control", "value": "no-cache" },
          { "key": "X-Content-Type-Options", "value": "nosniff" },
          { "key": "X-Frame-Options", "value": "SAMEORIGIN" }
        ]
      }
    ],
    "rewrites": [{ "source": "**", "destination": "/index.html" }]
  }
}
            """.trimIndent()
            val netlifyToml = """
[build]
  command = ""
  publish = "public"

[[headers]]
  for = "/*"
  [headers.values]
    X-Content-Type-Options = "nosniff"
    X-Frame-Options = "SAMEORIGIN"
    Referrer-Policy = "strict-origin-when-cross-origin"

[[headers]]
  for = "/index.html"
  [headers.values]
    Cache-Control = "no-cache"

[[redirects]]
  from = "/*"
  to = "/index.html"
  status = 200
            """.trimIndent()
            val netlifyRedirects = "/* /index.html 200\n"
            val quickstart = """
RAINBOW POOLS ADMIN WEBSITE — HOSTED SERVER QUICKSTART
======================================================

This bundle contains your full Rainbow Pools Admin Portal ready to deploy
with automatic HTTPS/SSL on any modern web host. All data syncs bidirectionally with
Firebase Firestore + your Android app using timestamp protection.

OPTION 1 — NETLIFY (Fastest, zero CLI)
  1. Open your Netlify project -> Deploys (https://app.netlify.com/projects/rainbowpools/deploys).
  2. Unzip this folder and drag EITHER the unzipped folder OR the `public` folder onto the Netlify Deploys drop area.
  3. Your portal is live immediately at https://rainbowpools.netlify.app (or your custom domain).

OPTION 2 — FIREBASE HOSTING (Same project as Firestore)
  1. Unzip this folder on your computer.
  2. Run: npm install -g firebase-tools && firebase login
  3. Run: firebase init hosting (select existing Firebase project, public dir = "public")
  4. Run: firebase deploy --only hosting

OPTION 3 — CUSTOM VPS / NGINX SERVER
  1. Upload the contents of `public/` to `/var/www/rainbowpools/`.
  2. Point Nginx `root /var/www/rainbowpools;` with `try_files ${'$'}uri /index.html;`.
  3. Run `certbot --nginx` for free auto-renewing Let's Encrypt HTTPS.
            """.trimIndent()

            ZipOutputStream(out).use { zos ->
                for (asset in webAssets) {
                    runCatching {
                        val bytes = context.assets.open("webadmin/$asset").use { it.readBytes() }
                        // Place at ZIP root so Netlify Drop works even if user drops the whole unzipped folder
                        zos.putNextEntry(ZipEntry(asset))
                        zos.write(bytes)
                        zos.closeEntry()
                        // Also place inside public/ for Firebase Hosting and Git-based Netlify/Cloudflare builds
                        zos.putNextEntry(ZipEntry("public/$asset"))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
                val redirectsBytes = netlifyRedirects.toByteArray(StandardCharsets.UTF_8)
                zos.putNextEntry(ZipEntry("_redirects"))
                zos.write(redirectsBytes)
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("public/_redirects"))
                zos.write(redirectsBytes)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("firebase.json"))
                zos.write(firebaseJson.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("netlify.toml"))
                zos.write(netlifyToml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("HOSTING_QUICKSTART.txt"))
                zos.write(quickstart.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            return out.toByteArray()
        }

        fun shareHostedDeployPackage(context: Context) {
            val outFile = File(context.cacheDir, "rainbow-pools-hosted-site.zip")
            outFile.writeBytes(buildHostedDeployZipBytes(context))
            val fileUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, fileUri)
                putExtra(Intent.EXTRA_SUBJECT, "Rainbow Pools Hosted Website Deployment Kit (.zip)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Ready-to-deploy Rainbow Pools Admin Website bundle (public/, firebase.json, netlify.toml, and hosting quickstart)."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Export Hosted Website Bundle (.zip)")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }
}
