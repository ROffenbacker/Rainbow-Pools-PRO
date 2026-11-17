package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
    var webAdminUrl by remember {
        mutableStateOf(
            webPrefs.getString("web_admin_portal_url", null)?.takeIf { it.isNotBlank() } ?: defaultWebAdminUrl
        )
    }
    var isEditingPortalUrl by remember { mutableStateOf(false) }
    var draftPortalUrl by remember(webAdminUrl) { mutableStateOf(webAdminUrl) }
    val stripeConfig by viewModel.stripeConfig.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val emailConfig by viewModel.emailConfig.collectAsState()
    val isSendingEmail by viewModel.isSendingEmail.collectAsState()
    val lastEmailStatus by viewModel.lastEmailDispatchStatus.collectAsState()

    var senderEmail by remember(emailConfig) { mutableStateOf(emailConfig.senderEmail) }
    var senderName by remember(emailConfig) { mutableStateOf(emailConfig.senderName) }
    var selectedPreset by remember(emailConfig) { mutableStateOf(emailConfig.providerPreset) }
    var smtpHost by remember(emailConfig) { mutableStateOf(emailConfig.smtpHost) }
    var smtpPortText by remember(emailConfig) { mutableStateOf(emailConfig.smtpPort.toString()) }
    var useSsl by remember(emailConfig) { mutableStateOf(emailConfig.useSsl) }
    var appPassword by remember(emailConfig) { mutableStateOf(emailConfig.appPassword) }
    var directSendEnabled by remember(emailConfig) { mutableStateOf(emailConfig.directSendEnabled) }
    var showPassword by remember { mutableStateOf(false) }

    var stripeAccountId by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.stripeAccountId ?: "acct_1N9PoolPro789")
    }
    var pubKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.publishableKey ?: "pk_test_51MzPoolCleaningLiveSec99")
    }
    var secretKey by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.secretKey ?: "sk_test_51MzPoolCleaningSecretKey")
    }
    var isLive by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.isLiveMode ?: false)
    }
    var autoInvoice by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.autoInvoicingEnabled ?: true)
    }
    var biometricEnabled by remember(stripeConfig) {
        mutableStateOf(stripeConfig?.biometricLockEnabled ?: false)
    }

    val syncDateFormat = SimpleDateFormat("h:mm:ss a", Locale.getDefault())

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

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = webAdminUrl,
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
                                            webAdminUrl = normalized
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
                                            webAdminUrl = defaultWebAdminUrl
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
                                text = if (isGoogleConnected) {
                                    "Live Cloud Sync Ready: Sign in with your same Google account on desktop for automatic 2-way updates."
                                } else {
                                    "Works without Google Account too: tap Export JSON -> open & edit on the desktop website -> Download & Import JSON back here."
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
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(webAdminUrl))
                                context.startActivity(intent)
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
                                clipboardManager.setText(AnnotatedString(webAdminUrl))
                                Toast.makeText(context, "Copied Web Admin URL!", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_web_admin_url_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy URL", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                            Text("Sync Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_desktop_json_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import JSON", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Direct Email & Graphic Report Integration Card
        item {
            val isReady = senderEmail.trim().contains("@") && appPassword.isNotBlank() && smtpHost.isNotBlank() && directSendEnabled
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
                                text = if (isReady) "HTML READY" else "SETUP NEEDED",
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
                                onValueChange = { smtpPortText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Port") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("email_smtp_port_input")
                            )
                        }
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
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(helpUrl))
                                context.startActivity(intent)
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

                    if (!lastEmailStatus.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = lastEmailStatus!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    fun buildDraftConfig(): EmailConfig {
                        val port = smtpPortText.toIntOrNull()?.takeIf { it > 0 } ?: selectedPreset.defaultPort
                        return EmailConfig(
                            senderEmail = senderEmail.trim(),
                            senderName = senderName.trim().ifBlank { EmailConfig.DEFAULT_SENDER_NAME },
                            replyToEmail = senderEmail.trim(),
                            smtpHost = smtpHost.trim().ifBlank { selectedPreset.defaultHost },
                            smtpPort = port,
                            useSsl = port == 465 || (selectedPreset.defaultUseSsl && port != 587),
                            appPassword = appPassword,
                            directSendEnabled = directSendEnabled,
                            providerPreset = selectedPreset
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
                                viewModel.updateEmailSettings(buildDraftConfig())
                                viewModel.sendTestGraphicEmail(context)
                            },
                            enabled = !isSendingEmail && senderEmail.contains("@") && appPassword.isNotBlank(),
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

        // Stripe Account Link Card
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
                                text = "Link Existing Stripe Account",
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
                        text = "Connect your pool business Stripe credentials to directly generate checkout links and process automated customer payments.",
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
                            Text("Automated Invoicing", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Auto-generate Stripe invoice when pool service report is finished", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            text = "Running on local device SQLite storage. Optional: connect a Google account via the top Account icon to enable multi-device Cloud Backup & Restore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!lastBackupMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastBackupMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(
                        text = "Pending Sync: ${syncInfo.pendingCount} records • Last sync: ${syncDateFormat.format(Date(syncInfo.lastSyncTimestamp))}",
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("export_backup_file_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export JSON", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("import_backup_file_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import JSON", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { viewModel.restoreLocalAutoBackup() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("restore_auto_backup_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Auto-Backup", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { viewModel.resetToSampleData() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.fillMaxWidth().height(40.dp).testTag("reset_sample_accounts_button"),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore Sample Accounts & Stops", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
