package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EmailConfig
import com.example.data.model.EmailProviderPreset
import com.example.ui.MainViewModel
import com.example.ui.components.CompanyBrandingStudioCard
import com.example.ui.components.TenantSaasControlCard
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalIsDarkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onTestBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.restoreBackupFromUri(uri)
        }
    }
    val defaultWebAdminUrl = stringResource(R.string.web_admin_portal_url)
    val webPrefs = remember { context.getSharedPreferences("company_settings", Context.MODE_PRIVATE) }
    var customWebAdminUrl by remember {
        mutableStateOf(webPrefs.getString("web_admin_portal_url", null)?.takeIf { it.isNotBlank() })
    }
    var isEditingPortalUrl by remember { mutableStateOf(false) }
    var draftPortalUrl by remember(customWebAdminUrl) { mutableStateOf(customWebAdminUrl ?: defaultWebAdminUrl) }
    val stripeConfig by viewModel.stripeConfig.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val localServerState by viewModel.localWebServerState.collectAsState()
    val emailConfig by viewModel.emailConfig.collectAsState()
    val allCustomers by viewModel.allCustomers.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val isSendingEmail by viewModel.isSendingEmail.collectAsState()
    val lastEmailStatus by viewModel.lastEmailDispatchStatus.collectAsState()
    val activeTenantProfile by viewModel.activeTenantProfile.collectAsState()
    val tenantInvitations by viewModel.tenantInvitations.collectAsState()
    val foundingTenantPathEnabled by viewModel.foundingTenantPathEnabled.collectAsState()
    val foundingDualWriteEnabled by viewModel.foundingDualWriteEnabled.collectAsState()
    val isRunningFoundingBackfill by viewModel.isRunningFoundingBackfill.collectAsState()
    val foundingBackfillReport by viewModel.foundingBackfillReport.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.refreshEmailConfigFromStore()
        viewModel.refreshTenantInvitations()
    }

    var senderEmail by remember(emailConfig) { mutableStateOf(emailConfig.senderEmail) }
    var senderName by remember(emailConfig) { mutableStateOf(emailConfig.senderName) }
    var selectedPreset by remember(emailConfig) { mutableStateOf(emailConfig.providerPreset) }
    var smtpHost by remember(emailConfig) { mutableStateOf(emailConfig.smtpHost) }
    var smtpPortText by remember(emailConfig) { mutableStateOf(emailConfig.smtpPort.toString()) }
    var useSsl by remember(emailConfig) { mutableStateOf(emailConfig.useSsl) }
    var appPassword by remember(emailConfig) { mutableStateOf(emailConfig.appPassword) }
    var directSendEnabled by remember(emailConfig) { mutableStateOf(emailConfig.directSendEnabled) }
    var allowAdminEmailInBulk by remember(emailConfig) { mutableStateOf(emailConfig.allowAdminEmailInBulk) }
    var showPassword by remember { mutableStateOf(false) }

    var stripeAccountId by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.stripeAccountId ?: "")
    }
    var pubKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.publishableKey ?: "")
    }
    var secretKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.secretKey ?: "")
    }
    var showStripeSecretKey by remember { mutableStateOf(false) }
    var isLive by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.isLiveMode ?: false)
    }
    var autoInvoice by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.autoInvoicingEnabled ?: true)
    }
    var biometricEnabled by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.biometricLockEnabled ?: false)
    }
    var adminPinDraft by remember(stripeConfig?.masterPin) {
        val pin = stripeConfig?.masterPin.orEmpty()
        mutableStateOf(if (com.example.util.CredentialHasher.isHashed(pin)) "" else pin.ifBlank { "1234" })
    }
    var showAdminPin by remember { mutableStateOf(false) }

    val appThemeMode by viewModel.appThemeMode.collectAsState()
    val alwaysRunWifiServer by viewModel.alwaysRunWifiServer.collectAsState()
    val activeTenantId by viewModel.activeTenantId.collectAsState()
    val activeBranding by viewModel.activeBranding.collectAsState()
    val availableTenantMemberships by viewModel.availableTenantMemberships.collectAsState()
    val isDarkActive = LocalIsDarkTheme.current
    val syncDateFormat = remember { SimpleDateFormat("h:mm:ss a", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Business & System Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Automatic Dark Theme & Appearance Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("settings_theme_mode_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = when (appThemeMode) {
                                    AppThemeMode.AUTO -> Icons.Default.BrightnessAuto
                                    AppThemeMode.DARK -> Icons.Default.DarkMode
                                    AppThemeMode.LIGHT -> Icons.Default.LightMode
                                    AppThemeMode.EMERALD_OASIS -> Icons.Default.WaterDrop
                                    AppThemeMode.SUNSET_CORAL -> Icons.Default.WbTwilight
                                    AppThemeMode.OBSIDIAN_CARBON -> Icons.Default.Contrast
                                    AppThemeMode.DEEP_REEF -> Icons.Default.Waves
                                    AppThemeMode.SUN_GLARE -> Icons.Default.WbSunny
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "App Themes & Appearance",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val activeLabel = if (appThemeMode == AppThemeMode.AUTO) {
                                    "Auto (${if (isDarkActive) "Lagoon Dark" else "Sunlit Light"})"
                                } else {
                                    appThemeMode.label
                                }
                                Text(
                                    text = "Active: $activeLabel • Tap top theme icon to cycle anytime",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = appThemeMode == mode,
                                onClick = { viewModel.setAppThemeMode(mode) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(mode.previewAccent)
                                    )
                                },
                                label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.testTag("theme_chip_${mode.name}")
                            )
                        }
                    }

                    val isAiPopupVisible by viewModel.isAiPopupVisible.collectAsState()
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Gemini Corner Pop-up",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Show removable AI helper pill in the bottom-right corner",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isAiPopupVisible,
                            onCheckedChange = { viewModel.setAiPopupVisible(it) },
                            modifier = Modifier.testTag("settings_ai_popup_switch")
                        )
                    }
                }
            }
        }

        // Desktop Web Admin Console (Free Website) Card
        item {
            val isGoogleConnected = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth().testTag("web_admin_portal_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Computer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.web_admin_portal_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "FREE WEBSITE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.web_admin_portal_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Unified Sync & Security Readiness Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_security_readiness_strip"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val cloudReady = isGoogleConnected && syncInfo.isOnline
                        val httpsReady = localServerState.isRunning && localServerState.sslEnabled
                        val pillItems = listOf(
                            Triple(
                                if (cloudReady) "Cloud Live" else if (isGoogleConnected) "Cloud Queued" else "Local Only",
                                cloudReady,
                                Icons.Default.CloudSync
                            ),
                            Triple(
                                if (httpsReady) "HTTPS + Token" else if (localServerState.isRunning) "Wi-Fi Ready" else "LAN Idle",
                                httpsReady,
                                Icons.Default.Lock
                            ),
                            Triple(
                                "Keystore Vault",
                                true,
                                Icons.Default.Security
                            )
                        )
                        pillItems.forEach { (label, active, icon) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            val displayedWebUrl = customWebAdminUrl
                                ?: if (localServerState.isRunning && localServerState.preferredUrl.isNotBlank()) localServerState.preferredUrl else defaultWebAdminUrl
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = displayedWebUrl,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { isEditingPortalUrl = !isEditingPortalUrl },
                                    modifier = Modifier.size(48.dp).testTag("edit_web_admin_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Website URL",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (isEditingPortalUrl) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = draftPortalUrl,
                                    onValueChange = { draftPortalUrl = it },
                                    label = { Text("Custom Hosting URL (Firebase / Netlify / Cloudflare)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("custom_web_admin_url_input")
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val normalized = draftPortalUrl.trim().let {
                                                if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
                                            }
                                            customWebAdminUrl = normalized
                                            webPrefs.edit().putString("web_admin_portal_url", normalized).apply()
                                            isEditingPortalUrl = false
                                            Toast.makeText(context, "Saved Portal URL!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f).height(40.dp).testTag("save_custom_web_url_button")
                                    ) {
                                        Text("Save URL")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            customWebAdminUrl = null
                                            draftPortalUrl = defaultWebAdminUrl
                                            webPrefs.edit().remove("web_admin_portal_url").apply()
                                            isEditingPortalUrl = false
                                        },
                                        modifier = Modifier.weight(1f).height(40.dp)
                                    ) {
                                        Text("Reset Default")
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = when {
                                    localServerState.isRunning && localServerState.sslEnabled && customWebAdminUrl == null ->
                                        "Encrypted HTTPS + Security Token Active: Tap 'Open Website' or open ${localServerState.httpsUrl} on your computer."
                                    localServerState.isRunning && customWebAdminUrl == null ->
                                        "Live Wi-Fi Server Active: Tap 'Open Website' to launch right here, or open ${localServerState.url} on your computer."
                                    isGoogleConnected ->
                                        "Live Cloud Sync Ready: Sign in with your same Google account on desktop for automatic 2-way updates."
                                    else ->
                                        "Tap Export JSON or Start Wi-Fi Server below to sync routes, customers, and invoices with your desktop browser."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val effectiveOpenUrl = customWebAdminUrl
                            ?: if (localServerState.isRunning) localServerState.buildTokenizedUrl(useLoopback = true) else defaultWebAdminUrl
                        val effectiveCopyUrl = customWebAdminUrl
                            ?: if (localServerState.isRunning) localServerState.buildTokenizedUrl(useLoopback = false) else defaultWebAdminUrl
                        Button(
                            onClick = {
                                val safeUrl = com.example.util.ReportShareHelper.sanitizeHttpUrl(effectiveOpenUrl, defaultWebAdminUrl)
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                }.onFailure {
                                    Toast.makeText(context, "Could not open browser for $safeUrl", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("open_web_admin_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Website", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(effectiveCopyUrl))
                                Toast.makeText(
                                    context,
                                    if (localServerState.isRunning && customWebAdminUrl == null) "Copied secure HTTPS + Token link!" else "Copied $effectiveCopyUrl",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_web_admin_url_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Secure URL", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.syncCloudNow() },
                            enabled = isGoogleConnected && syncInfo.isOnline && !syncInfo.isSyncing,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sync_web_admin_now_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_desktop_json_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import JSON", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Instant Wi-Fi Desktop Server + Hosted Server Deployment Kit
                    val isLiveWifi = localServerState.isLiveOnWifi
                    val isStandbyNoWifi = localServerState.isRunning && !localServerState.isWifiConnected
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isLiveWifi -> Color(0xFF10B981).copy(alpha = 0.12f)
                            isStandbyNoWifi -> Color(0xFFF59E0B).copy(alpha = 0.13f)
                            else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isLiveWifi -> Color(0xFF10B981).copy(alpha = 0.55f)
                                isStandbyNoWifi -> Color(0xFFF59E0B).copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("local_wifi_server_panel")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = if (isStandbyNoWifi) Icons.Default.WifiOff else Icons.Default.Wifi,
                                        contentDescription = null,
                                        tint = when {
                                            isLiveWifi -> Color(0xFF059669)
                                            isStandbyNoWifi -> Color(0xFFD97706)
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isLiveWifi -> "Wi-Fi Server LIVE"
                                            isStandbyNoWifi -> "Wi-Fi Server Standby • No Wi-Fi"
                                            else -> "Instant Wi-Fi Desktop Server"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isLiveWifi -> Color(0xFF047857)
                                            isStandbyNoWifi -> Color(0xFFB45309)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (isLiveWifi) {
                                Text(
                                    text = if (localServerState.sslEnabled) {
                                        "Live on Wi-Fi • Encrypted HTTPS + Security Token active:"
                                    } else {
                                        "Live on Wi-Fi • Open this address on your computer:"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (localServerState.sslEnabled) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "HTTPS Encrypted",
                                            tint = Color(0xFF059669),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = localServerState.preferredUrl,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF047857),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("local_wifi_server_url_text")
                                    )
                                }
                                if (localServerState.tokenMasked.isNotBlank()) {
                                    Text(
                                        text = "Token: ${localServerState.tokenMasked} • SHA-256: ${localServerState.certFingerprintSha256.take(17)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("local_ssl_token_summary")
                                    )
                                }
                                if (localServerState.lastSyncMessage.isNotBlank()) {
                                    Text(
                                        text = localServerState.lastSyncMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            val tokenized = localServerState.buildTokenizedUrl(useLoopback = false)
                                            clipboardManager.setText(AnnotatedString(tokenized))
                                            Toast.makeText(context, "Copied encrypted HTTPS + Token link!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("copy_local_wifi_url_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy HTTPS Link", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.toggleLocalWebServer() },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_local_web_server_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop Server", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (localServerState.sslEnabled) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.shareLocalSslRootCertificate() },
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_local_ssl_cert_button"),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Install Trust Cert", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.rotateLocalWebSecurityToken() },
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("rotate_local_ssl_token_button"),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Rotate Token", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { viewModel.shareHostedDeploymentBundle() },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_hosted_site_bundle_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export Hosted Website Kit (.zip)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else if (isStandbyNoWifi) {
                                Text(
                                    text = "Your phone is currently on cellular or offline. The local LAN portal is paused in standby and will automatically go live the moment you reconnect to Wi-Fi.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("local_wifi_server_standby_text")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { viewModel.refreshLocalWebWifiStatus() },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_local_wifi_status_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Check Wi-Fi", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.toggleLocalWebServer() },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_local_web_server_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop Server", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { viewModel.shareHostedDeploymentBundle() },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_hosted_site_bundle_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export Hosted Website Kit (.zip)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Text(
                                    text = "Run the admin website directly from your phone over Wi-Fi, or export the complete Hosted Website Kit (.zip) ready for Firebase Hosting, Netlify, Cloudflare Pages, or a VPS.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.toggleLocalWebServer() },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_local_web_server_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Start Wi-Fi Server", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.shareHostedDeploymentBundle() },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_hosted_site_bundle_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Hosted Site Kit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = "Always Run Wi-Fi Server in Background",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Keep local server alive across app switches, lock screen, and Field Tech sessions",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = alwaysRunWifiServer,
                                    onCheckedChange = { viewModel.setAlwaysRunWifiServer(it) },
                                    modifier = Modifier.testTag("always_run_wifi_server_switch")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Pin Same IP Address (e.g. 192.168.4.206)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "To keep your server address from changing when reconnecting to Wi-Fi: in your Android Wi-Fi network settings, set Privacy to 'Use device MAC' and IP Settings to 'Static' (IP: 192.168.4.206, Gateway: 192.168.4.1).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Multi-Tenant Company Workspace Switcher & White-Label Branding Studio
        item {
            CompanyBrandingStudioCard(
                activeTenantId = activeTenantId,
                activeBranding = activeBranding,
                availableMemberships = availableTenantMemberships,
                onSwitchTenant = { tenantId -> viewModel.switchActiveTenant(tenantId) },
                onSaveBranding = { updated -> viewModel.updateCompanyBranding(updated) },
                onResetBranding = { viewModel.resetBrandingToFoundingDefault() },
                onRegisterCompany = { name, primaryHex, secondaryHex, accentHex, customEnabled ->
                    viewModel.registerCompanyTenant(
                        companyName = name,
                        primaryColorHex = primaryHex,
                        secondaryColorHex = secondaryHex,
                        accentColorHex = accentHex,
                        enableCustomTheme = customEnabled
                    )
                }
            )
        }

        // Phase 4/5 SaaS Entitlements, Team Invitations & Rainbow Pools Zero-Downtime Migration
        item {
            TenantSaasControlCard(
                profile = activeTenantProfile,
                activeCustomerCount = allCustomers.count { it.isActive },
                activeTechnicianCount = allTechnicians.count { it.isActive },
                invitations = tenantInvitations,
                foundingTenantPathEnabled = foundingTenantPathEnabled,
                foundingDualWriteEnabled = foundingDualWriteEnabled,
                isRunningBackfill = isRunningFoundingBackfill,
                backfillReport = foundingBackfillReport,
                onRefreshInvitations = { viewModel.refreshTenantInvitations() },
                onCreateInvitation = { email, role -> viewModel.createTenantInvitation(email, role) },
                onRevokeInvitation = { inviteId -> viewModel.revokeTenantInvitation(inviteId) },
                onAcceptInvitation = { code -> viewModel.acceptTenantInvitation(code) },
                onRunBackfill = { dryRun -> viewModel.runFoundingTenantBackfill(dryRun) },
                onToggleDualWrite = { enabled -> viewModel.setFoundingDualWriteEnabled(enabled) },
                onToggleFoundingTenantPath = { enabled -> viewModel.setFoundingTenantPathEnabled(enabled) }
            )
        }

        // Direct Email & Graphic Report Integration Card
        item {
            val trimmedSender = senderEmail.trim()
            val hasValidSender = com.example.util.DirectEmailSender.isValidEmailAddress(trimmedSender)
            val parsedPort = smtpPortText.toIntOrNull()?.takeIf { it in 1..65535 } ?: selectedPreset.defaultPort
            val resolvedHost = smtpHost.trim().ifBlank { selectedPreset.defaultHost }
            val isReady = hasValidSender && appPassword.replace(" ", "").isNotBlank() && resolvedHost.isNotBlank() && directSendEnabled
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isReady) Color(0xFF10B981).copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth().testTag("email_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.email_settings_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isReady) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
                        ) {
                            Text(
                                text = if (isReady) "HTML READY" else if (!directSendEnabled) "PAUSED" else "SETUP NEEDED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isReady) Color(0xFF2E7D32) else Color(0xFFE65100),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.email_settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = senderEmail,
                            onValueChange = { next ->
                                senderEmail = next
                                val detected = EmailProviderPreset.detectFromEmail(next)
                                if (detected != EmailProviderPreset.CUSTOM) {
                                    selectedPreset = detected
                                    smtpHost = detected.defaultHost
                                    smtpPortText = detected.defaultPort.toString()
                                    useSsl = detected.defaultUseSsl
                                }
                            },
                            label = { Text("Your Sending Email (From & Reply-To)") },
                            isError = trimmedSender.isNotBlank() && !hasValidSender,
                            supportingText = if (trimmedSender.isNotBlank() && !hasValidSender) {
                                { Text("Enter a valid email address (e.g. name@gmail.com)") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("email_sender_input")
                        )

                        OutlinedTextField(
                            value = senderName,
                            onValueChange = { senderName = it },
                            label = { Text("Business Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("email_display_name_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Mail Provider Preset",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EmailProviderPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = {
                                    selectedPreset = preset
                                    if (preset != EmailProviderPreset.CUSTOM) {
                                        smtpHost = preset.defaultHost
                                        smtpPortText = preset.defaultPort.toString()
                                        useSsl = preset.defaultUseSsl
                                    }
                                },
                                label = { Text(preset.displayName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.testTag("email_preset_${preset.name}")
                            )
                        }
                    }

                    if (selectedPreset == EmailProviderPreset.CUSTOM) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = smtpHost,
                                onValueChange = { smtpHost = it },
                                label = { Text("SMTP Server") },
                                singleLine = true,
                                modifier = Modifier.weight(2f).testTag("email_smtp_host_input")
                            )
                            OutlinedTextField(
                                value = smtpPortText,
                                onValueChange = { next ->
                                    val digits = next.filter { ch -> ch.isDigit() }
                                    smtpPortText = digits
                                    if (digits == "465") useSsl = true
                                    else if (digits == "587") useSsl = false
                                },
                                label = { Text("Port") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("email_smtp_port_input")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (useSsl) "Security: Implicit SSL/TLS (Port 465)" else "Security: STARTTLS (Port 587)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Switch(
                                checked = useSsl,
                                onCheckedChange = { useSsl = it },
                                modifier = Modifier.testTag("email_use_ssl_switch")
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "SMTP: $resolvedHost:$parsedPort (${if (useSsl || parsedPort == 465) "SSL/TLS" else "STARTTLS"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = appPassword,
                        onValueChange = { appPassword = it },
                        label = { Text("${selectedPreset.displayName} App Password") },
                        placeholder = { Text("16-character App Password (spaces optional)") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("email_app_password_input")
                    )

                    selectedPreset.helpUrl?.let { helpUrl ->
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val safeUrl = com.example.util.ReportShareHelper.sanitizeHttpUrl(helpUrl, "https://myaccount.google.com/apppasswords")
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                }.onFailure {
                                    Toast.makeText(context, "Unable to open browser link.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_gmail_app_password_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (selectedPreset == EmailProviderPreset.GMAIL) {
                                    stringResource(R.string.email_settings_app_password_cta)
                                } else {
                                    "Open ${selectedPreset.displayName} Security Settings"
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Send All Emails Directly", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Bypass share sheet so reports & invoices keep full HTML graphics", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = directSendEnabled,
                            onCheckedChange = { directSendEnabled = it },
                            modifier = Modifier.testTag("direct_email_toggle_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val activeAccounts = remember(allCustomers) { allCustomers.filter { it.isActive } }
                    val adminExclusions = remember(senderEmail, stripeConfig?.companyEmail, allTechnicians) {
                        buildSet {
                            com.example.util.DirectEmailSender.extractValidEmailStrings(senderEmail).forEach { add(it.lowercase()) }
                            com.example.util.DirectEmailSender.extractValidEmailStrings(stripeConfig?.companyEmail.orEmpty()).forEach { add(it.lowercase()) }
                            allTechnicians.filter { it.isLead }.forEach { tech ->
                                com.example.util.DirectEmailSender.extractValidEmailStrings(tech.email).forEach { add(it.lowercase()) }
                            }
                        }
                    }
                    val auditStats = remember(activeAccounts, adminExclusions, allowAdminEmailInBulk) {
                        var missing = 0
                        var invalid = 0
                        var adminMatch = 0
                        var ready = 0
                        val uniqueInboxes = mutableSetOf<String>()
                        activeAccounts.forEach { c ->
                            val raw = c.email.trim()
                            if (raw.isEmpty()) {
                                missing++
                            } else {
                                val valid = com.example.util.DirectEmailSender.extractValidEmailStrings(raw)
                                if (valid.isEmpty()) {
                                    invalid++
                                } else {
                                    val matchesAdmin = valid.all { adminExclusions.contains(it.lowercase()) }
                                    if (matchesAdmin) adminMatch++
                                    if (!matchesAdmin || allowAdminEmailInBulk) {
                                        ready++
                                        valid.forEach { uniqueInboxes.add(it.lowercase()) }
                                    }
                                }
                            }
                        }
                        intArrayOf(ready, activeAccounts.size, missing, invalid, adminMatch, uniqueInboxes.size)
                    }
                    val readyAccounts = auditStats[0]
                    val totalActive = auditStats[1]
                    val missingCount = auditStats[2]
                    val invalidCount = auditStats[3]
                    val adminMatchCount = auditStats[4]
                    val uniqueInboxCount = auditStats[5]

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (readyAccounts > 0) {
                            Color(0xFF10B981).copy(alpha = 0.09f)
                        } else {
                            Color(0xFFF59E0B).copy(alpha = 0.12f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (readyAccounts > 0) Color(0xFF10B981).copy(alpha = 0.35f)
                            else Color(0xFFF59E0B).copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("android_email_audit_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "BULK RECIPIENT COVERAGE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$readyAccounts / $totalActive Active Accounts Ready",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (readyAccounts > 0) Color(0xFF047857) else Color(0xFFB45309)
                            )
                            Text(
                                text = if (allowAdminEmailInBulk) {
                                    "$missingCount missing • $invalidCount invalid • $uniqueInboxCount unique inbox${if (uniqueInboxCount == 1) "" else "es"} (admin/test mode ON)"
                                } else {
                                    "$missingCount missing • $invalidCount invalid • $adminMatchCount admin-email match"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Allow Admin/Sender Email in Bulk",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Syncs with Website Audit & Bulk Email (${adminMatchCount} match)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = allowAdminEmailInBulk,
                                    onCheckedChange = { checked ->
                                        allowAdminEmailInBulk = checked
                                        viewModel.setAllowAdminEmailInBulk(checked)
                                    },
                                    modifier = Modifier.testTag("allow_admin_bulk_email_switch")
                                )
                            }
                        }
                    }

                    lastEmailStatus?.takeIf { it.isNotBlank() }?.let { statusText ->
                        val isErrorStatus = statusText.contains("rejected", ignoreCase = true) ||
                            statusText.contains("error", ignoreCase = true) ||
                            statusText.contains("could not", ignoreCase = true) ||
                            statusText.contains("invalid", ignoreCase = true) ||
                            statusText.contains("turn on", ignoreCase = true) ||
                            statusText.contains("before sending", ignoreCase = true)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isErrorStatus) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (isErrorStatus) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    fun buildDraftConfig(): EmailConfig {
                        val port = smtpPortText.toIntOrNull()?.takeIf { it in 1..65535 } ?: selectedPreset.defaultPort
                        val effectiveSsl = if (selectedPreset == EmailProviderPreset.CUSTOM) {
                            useSsl
                        } else {
                            port == 465 || (selectedPreset.defaultUseSsl && port != 587)
                        }
                        return EmailConfig(
                            senderEmail = senderEmail.trim(),
                            senderName = senderName.trim().ifBlank { EmailConfig.DEFAULT_SENDER_NAME },
                            replyToEmail = senderEmail.trim(),
                            smtpHost = smtpHost.trim().ifBlank { selectedPreset.defaultHost },
                            smtpPort = port,
                            useSsl = effectiveSsl,
                            appPassword = appPassword,
                            directSendEnabled = directSendEnabled,
                            providerPreset = selectedPreset,
                            allowAdminEmailInBulk = allowAdminEmailInBulk
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.updateEmailSettings(buildDraftConfig()) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_email_settings_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.email_settings_save_btn), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                viewModel.sendTestGraphicEmail(context, configOverride = buildDraftConfig())
                            },
                            enabled = !isSendingEmail && hasValidSender && appPassword.replace(" ", "").isNotBlank() && resolvedHost.isNotBlank() && directSendEnabled,
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("send_test_email_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isSendingEmail) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sending...", maxLines = 1)
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Test", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Zelle & Cash App Direct Funding Card (Temporary Default)
        item {
            val directFunding by viewModel.directFundingConfig.collectAsState()
            var zelleHandleInput by remember(directFunding.zelleHandle) { mutableStateOf(directFunding.zelleHandle) }
            var cashAppTagInput by remember(directFunding.cashAppTag) { mutableStateOf(directFunding.cashAppTag) }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("direct_funding_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Paid,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Zelle & Cash App Funding",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "DEFAULT ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF059669),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Invoices and payment shares temporarily default to Zelle & Cash App for zero-fee direct funding. Stripe remains preserved below whenever you choose to re-enable it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = zelleHandleInput,
                            onValueChange = { zelleHandleInput = it },
                            label = { Text("Zelle Email or Phone") },
                            placeholder = { Text("(813) 701-4485 or name@email.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_zelle_handle_input")
                        )

                        OutlinedTextField(
                            value = cashAppTagInput,
                            onValueChange = { cashAppTagInput = it },
                            label = { Text("Cash App \$Cashtag") },
                            placeholder = { Text("\$YourPoolBusiness") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_cashapp_tag_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            viewModel.updateDirectFundingSettings(zelleHandleInput, cashAppTagInput)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_direct_funding_button")
                    ) {
                        Text("Save Zelle & Cash App Defaults")
                    }
                }
            }
        }

        // Stripe Account Link Card (Preserved Secondary Rail)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("stripe_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Link Existing Stripe Account (Secondary)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://dashboard.stripe.com/"))
                                context.startActivity(intent)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Launch,
                                contentDescription = "Open Stripe",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Preserved optional Stripe configuration. You can still record Stripe Card / ACH payments or switch back to Stripe checkout anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = stripeAccountId,
                            onValueChange = { stripeAccountId = it },
                            label = { Text("Stripe Account ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("stripe_account_id_input")
                        )

                        OutlinedTextField(
                            value = pubKey,
                            onValueChange = { pubKey = it },
                            label = { Text("Publishable Key (pk_...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("stripe_pub_key_input")
                        )

                        OutlinedTextField(
                            value = secretKey,
                            onValueChange = { secretKey = it },
                            label = { Text("Restricted / Secret Key (sk_...)") },
                            placeholder = { Text("Optional: enter sk_... key locally") },
                            visualTransformation = if (showStripeSecretKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showStripeSecretKey = !showStripeSecretKey }) {
                                    Icon(
                                        imageVector = if (showStripeSecretKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showStripeSecretKey) "Hide secret key" else "Show secret key"
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("stripe_secret_key_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Production Live Mode", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Switch from Stripe test sandbox to live card charges", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isLive, onCheckedChange = { isLive = it }, modifier = Modifier.testTag("stripe_live_mode_switch"))
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monthly Billing Cycle (Once Per Month)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Bill active customers once per calendar month from Billing (never after every visit)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = autoInvoice, onCheckedChange = { autoInvoice = it }, modifier = Modifier.testTag("auto_invoicing_switch"))
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            viewModel.updateStripeSettings(
                                stripeAccountId,
                                pubKey,
                                secretKey,
                                isLive,
                                autoInvoice,
                                biometricEnabled
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_stripe_settings_button")
                    ) {
                        Text("Save Stripe Credentials")
                    }
                }
            }
        }

        // Admin & Master PIN Security Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_pin_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Admin & Master Access PIN",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Set the 4-digit PIN used to unlock Admin Portal, Route Dispatch, Settings, and Web Admin sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = adminPinDraft,
                        onValueChange = { next ->
                            if (next.length <= 4 && next.all { it.isDigit() }) {
                                adminPinDraft = next
                            }
                        },
                        label = { Text("4-Digit Admin PIN") },
                        placeholder = { Text("e.g. 9142") },
                        visualTransformation = if (showAdminPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        trailingIcon = {
                            IconButton(
                                onClick = { showAdminPin = !showAdminPin },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showAdminPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showAdminPin) "Hide Admin PIN" else "Show Admin PIN"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_master_pin_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { viewModel.updateAdminPin(adminPinDraft) },
                        enabled = adminPinDraft.length == 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_admin_pin_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Admin PIN", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Biometric Security Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("biometric_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Biometric Authentication",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Require fingerprint or biometric scan before accessing client gate codes, billing, and Stripe financials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lock App with Biometrics", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Enforce fingerprint or face unlock on app start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = {
                                biometricEnabled = it
                                viewModel.updateStripeSettings(
                                    stripeAccountId,
                                    pubKey,
                                    secretKey,
                                    isLive,
                                    autoInvoice,
                                    it
                                )
                            },
                            modifier = Modifier.testTag("biometric_toggle_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onTestBiometric,
                        modifier = Modifier.fillMaxWidth().testTag("test_biometric_button")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test Biometric Prompt Now")
                    }
                }
            }
        }

        // Data Backup & Cloud Recovery Center Card
        item {
            val isBackingUp by viewModel.isBackingUp.collectAsState()
            val lastBackupMessage by viewModel.lastBackupMessage.collectAsState()
            val isGoogleConnected = Firebase.auth.currentUser != null

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("cloud_backup_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Data Backup & Cloud Recovery",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                !isGoogleConnected -> MaterialTheme.colorScheme.primaryContainer
                                syncInfo.isOnline -> Color(0xFFE8F5E9)
                                else -> Color(0xFFFFF3E0)
                            }
                        ) {
                            Text(
                                text = when {
                                    !isGoogleConnected -> "LOCAL MODE"
                                    syncInfo.isOnline -> "ONLINE"
                                    else -> "OFFLINE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !isGoogleConnected -> MaterialTheme.colorScheme.primary
                                    syncInfo.isOnline -> Color(0xFF2E7D32)
                                    else -> Color(0xFFE65100)
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Status: ${syncInfo.message}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            !isGoogleConnected -> MaterialTheme.colorScheme.primary
                            syncInfo.isOnline -> Color(0xFF2E7D32)
                            else -> Color(0xFFE65100)
                        }
                    )

                    if (!isGoogleConnected) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Running in local-first mode (no Google account needed to start). Tap the top Cloud Upload icon or Account icon anytime to connect your Google account and upload to Firebase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    lastBackupMessage?.takeIf { it.isNotBlank() }?.let { backupMsg ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = backupMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val formattedLastSync = if (syncInfo.lastSyncTimestamp > 0L) {
                        syncDateFormat.format(Date(syncInfo.lastSyncTimestamp))
                    } else {
                        "Not yet synced"
                    }
                    Text(
                        text = "Pending Sync: ${syncInfo.pendingCount} records • Last sync: $formattedLastSync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Tier 1: Cloud Backup & Restore Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.backupAllDataToCloud() },
                            enabled = !isBackingUp && isGoogleConnected && syncInfo.isOnline,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("backup_to_cloud_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBackingUp) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Backing up...", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Backup to Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        FilledTonalButton(
                            onClick = { viewModel.restoreAllDataFromCloud() },
                            enabled = !isBackingUp && isGoogleConnected && syncInfo.isOnline,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("restore_from_cloud_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Tier 2: Offline File Export & Local Auto-Backup Restore
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.exportLocalBackupFile(context) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("export_backup_file_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export JSON", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("import_backup_file_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { viewModel.restoreLocalAutoBackup() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp).testTag("restore_auto_backup_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore Local Auto-Backup", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Notification Dispatch Test
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Customer Alerts & Dispatch Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Trigger real-time reminders and schedule change alerts for customers on today's route.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.sendScheduleChangeNotification("Active Route")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("test_schedule_alert_button")
                        ) {
                            Text("Schedule Alert", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                val firstCust = viewModel.allCustomers.value.firstOrNull()
                                if (firstCust != null) {
                                    viewModel.sendTestAppointmentReminder(firstCust)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("test_appointment_reminder_button")
                        ) {
                            Text("Arrival Reminder", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
