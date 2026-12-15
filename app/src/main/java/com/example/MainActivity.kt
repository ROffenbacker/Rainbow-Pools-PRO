package com.example

import android.Manifest
import android.content.DialogInterface
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.MyApplicationTheme

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseLocationGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineLocationGranted || coarseLocationGranted) {
            // Location access available
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check before UI or Firebase operations
        com.example.util.configureAppCheck(this, intent)
        enableEdgeToEdge()
        applyImmersiveNavigationBar()

        requestRequiredPermissions()
        intent?.getStringExtra("extra_route_update_day")?.let { routeDay ->
            viewModel.handleRouteUpdateNotificationTap(routeDay)
        }

        setContent {
            val themeMode by viewModel.appThemeMode.collectAsState()
            val activeBranding by viewModel.activeBranding.collectAsState()
            MyApplicationTheme(
                themeMode = themeMode,
                companyBranding = activeBranding
            ) {
                MainScreen(
                    viewModel = viewModel,
                    onTriggerBiometric = { showBiometricPrompt() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val app = application as? PoolApplication ?: return
        val wifiPrefs = getSharedPreferences("company_settings", MODE_PRIVATE)
        val alwaysRunWifi = wifiPrefs.getBoolean("wifi_server_always_on", true)
        val isRobolectric = Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (alwaysRunWifi && !isRobolectric) {
            if (!app.localWebAdminServer.areSocketsHealthy()) {
                Thread({
                    runCatching {
                        app.localWebAdminServer.start()
                        app.localWebAdminServer.updateWifiNetworkState()
                    }
                }, "RainbowPools-WebAdmin-Boot").apply {
                    isDaemon = true
                    start()
                }
            }
            if (!app.localWebAdminServer.areSocketsHealthy() || !com.example.service.LocalWebServerService.isServiceActive) {
                com.example.service.LocalWebServerService.startServer(this)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.util.NotificationHelper.setForegroundActivity(this)
        applyImmersiveNavigationBar()
        val isRobolectric = Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (!isRobolectric) {
            val app = application as? PoolApplication
            runCatching { app?.repository?.onAppForeground() }
        }
    }

    override fun onPause() {
        com.example.util.NotificationHelper.clearForegroundActivity(this)
        super.onPause()
    }

    override fun onStop() {
        com.example.util.NotificationHelper.clearForegroundActivity(this)
        super.onStop()
        val isRobolectric = Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (!isRobolectric) {
            val app = application as? PoolApplication
            runCatching { app?.repository?.flushOnAppBackground() }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveNavigationBar()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyImmersiveNavigationBar()
    }

    private fun applyImmersiveNavigationBar() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.example.util.configureAppCheck(this, intent)
        intent.getStringExtra("extra_route_update_day")?.let { routeDay ->
            viewModel.handleRouteUpdateNotificationTap(routeDay)
        }
    }

    private fun requestRequiredPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun showBiometricPrompt() {
        val biometricManager = BiometricManager.from(this)
        val canAuthenticate = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        )

        if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Biometrics not enrolled on device. Enter PIN to unlock.", Toast.LENGTH_SHORT).show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cancellationSignal = CancellationSignal()

            val brandTitle = viewModel.activeBranding.value.companyName.ifBlank { "Rainbow Pools" }
            val biometricPrompt = BiometricPrompt.Builder(this)
                .setTitle("$brandTitle Security Login")
                .setSubtitle("Verify identity to access customer records and Stripe accounts")
                .setNegativeButton("Use PIN", mainExecutor) { _, _ ->
                    // User opted for PIN fallback
                }
                .build()

            biometricPrompt.authenticate(
                cancellationSignal,
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        super.onAuthenticationSucceeded(result)
                        viewModel.unlockAppBiometricSuccess()
                        Toast.makeText(this@MainActivity, "Biometric authentication successful!", Toast.LENGTH_SHORT).show()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            Toast.makeText(this@MainActivity, "Biometric: $errString", Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        Toast.makeText(this@MainActivity, "Biometric not recognized. Try again or enter PIN.", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        } else {
            Toast.makeText(this, "Biometrics not supported on this Android version. Please enter PIN.", Toast.LENGTH_SHORT).show()
        }
    }
}
