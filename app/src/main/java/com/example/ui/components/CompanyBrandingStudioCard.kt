package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.CompanyBranding
import com.example.data.model.TenantMembership
import com.example.ui.theme.contrastingOnColor
import com.example.ui.theme.parseBrandingColorOrNull
import com.example.util.ReportShareHelper

private data class BrandPalettePreset(
    val label: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String
)

private val BRAND_PALETTE_PRESETS = listOf(
    BrandPalettePreset("Midnight Lagoon", "#0891B2", "#081D38", "#F5BD02"),
    BrandPalettePreset("Slate Aqua", "#0284C7", "#0F172A", "#10B981"),
    BrandPalettePreset("Emerald Resort", "#059669", "#064E3B", "#FBBF24"),
    BrandPalettePreset("Royal Indigo", "#4F46E5", "#1E1B4B", "#14B8A6"),
    BrandPalettePreset("Sunset Coastal", "#EA580C", "#1E293B", "#0EA5E9"),
    BrandPalettePreset("Crimson Elite", "#BE123C", "#1F2937", "#F59E0B")
)

/**
 * Multi-Tenant Company Workspace Switcher & White-Label Branding Studio.
 * Uses Android's zero-permission Photo Picker (`PickVisualMedia`) for company logos
 * so the app requires no broad media/storage permissions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanyBrandingStudioCard(
    activeTenantId: String,
    activeBranding: CompanyBranding,
    availableMemberships: List<TenantMembership>,
    onSwitchTenant: (String) -> Unit,
    onSaveBranding: (CompanyBranding) -> Unit,
    onResetBranding: () -> Unit,
    onRegisterCompany: (
        companyName: String,
        primaryHex: String,
        secondaryHex: String,
        accentHex: String,
        enableCustomTheme: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var companyName by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.companyName)
    }
    var portalTitle by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.customerPortalTitle)
    }
    var supportPhone by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.supportPhone)
    }
    var supportEmail by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.supportEmail)
    }
    var tagline by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.tagline)
    }
    var licenseNumber by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.licenseNumber)
    }
    var websiteUrl by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.websiteUrl)
    }
    var officeAddress by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.officeAddress)
    }
    var primaryHex by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.primaryColorHex)
    }
    var secondaryHex by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.secondaryColorHex)
    }
    var accentHex by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.accentColorHex)
    }
    var logoUrl by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.logoUrl)
    }
    var isCustomThemeEnabled by remember(activeTenantId, activeBranding) {
        mutableStateOf(activeBranding.isCustomThemeEnabled)
    }
    var showAddCompanyDialog by remember { mutableStateOf(false) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val compactLogo = ReportShareHelper.uriToCompactDataUrl(context, uri, maxDim = 256)
            if (!compactLogo.isNullOrBlank()) {
                logoUrl = compactLogo
            }
        }
    }

    val previewPrimary = parseBrandingColorOrNull(primaryHex) ?: MaterialTheme.colorScheme.primary
    val previewSecondary = parseBrandingColorOrNull(secondaryHex) ?: MaterialTheme.colorScheme.secondary
    val previewAccent = parseBrandingColorOrNull(accentHex) ?: MaterialTheme.colorScheme.tertiary
    val previewOnPrimary = contrastingOnColor(previewPrimary)
    val isHexValid = parseBrandingColorOrNull(primaryHex) != null &&
        parseBrandingColorOrNull(secondaryHex) != null &&
        parseBrandingColorOrNull(accentHex) != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("branding_studio_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Company Workspace & White-Label Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Switch isolated company workspaces or customize brand colors, logo & outbound reports",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Active Workspace Switcher Row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Company Workspace",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FilledTonalButton(
                        onClick = { showAddCompanyDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("branding_add_company_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddBusiness,
                            contentDescription = "Add Company Workspace",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Company")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableMemberships.forEach { membership ->
                        val selected = membership.tenantId == activeTenantId
                        FilterChip(
                            selected = selected,
                            onClick = { onSwitchTenant(membership.tenantId) },
                            label = {
                                Text(
                                    text = membership.companyName.ifBlank { membership.tenantId },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (selected) Icons.Default.Check else Icons.Default.Apartment,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("tenant_switcher_chip_${membership.tenantId}")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Live Executive Letterhead & Email Header Preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_live_preview_banner")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(previewAccent)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(previewSecondary, previewPrimary)
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val decodedLogo = remember(logoUrl) {
                                    ReportShareHelper.decodePhotoModelForCompose(logoUrl)
                                }
                                if (decodedLogo != null) {
                                    AsyncImage(
                                        model = decodedLogo,
                                        contentDescription = "Custom Company Logo Preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.5.dp, previewAccent, RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(previewAccent.copy(alpha = 0.22f))
                                            .border(1.5.dp, previewAccent, RoundedCornerShape(12.dp))
                                    ) {
                                        Text(
                                            text = companyName.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "RP" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = previewOnPrimary
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = companyName.ifBlank { "Company Name" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = previewOnPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tagline.ifBlank { portalTitle.ifBlank { "Licensed Pool Care & Water Chemistry" } },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = previewOnPrimary.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (licenseNumber.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = previewOnPrimary.copy(alpha = 0.14f),
                                            border = BorderStroke(0.8.dp, previewAccent.copy(alpha = 0.8f))
                                        ) {
                                            Text(
                                                text = "LIC #${licenseNumber.trim().uppercase()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = previewOnPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = previewAccent
                                ) {
                                    Text(
                                        text = if (isCustomThemeEnabled) "LIVE" else "DEFAULT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = contrastingOnColor(previewAccent),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            val footerParts = buildList {
                                if (supportPhone.isNotBlank()) add(supportPhone.trim())
                                if (supportEmail.isNotBlank()) add(supportEmail.trim())
                                if (websiteUrl.isNotBlank()) add(websiteUrl.trim().removePrefix("https://").removePrefix("http://"))
                            }
                            if (footerParts.isNotEmpty() || officeAddress.isNotBlank()) {
                                HorizontalDivider(color = previewOnPrimary.copy(alpha = 0.18f))
                                Text(
                                    text = buildString {
                                        if (footerParts.isNotEmpty()) append(footerParts.joinToString("  •  "))
                                        if (officeAddress.isNotBlank()) {
                                            if (isNotEmpty()) append("\n")
                                            append(officeAddress.trim().replace("\n", " • "))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = previewOnPrimary.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Custom Theme Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Enable Custom White-Label Theme",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Applies custom brand palette across Android UI and outbound HTML reports",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isCustomThemeEnabled,
                    onCheckedChange = { isCustomThemeEnabled = it },
                    modifier = Modifier.testTag("branding_custom_theme_switch")
                )
            }

            // Company Identity Fields
            OutlinedTextField(
                value = companyName,
                onValueChange = { companyName = it.take(80) },
                label = { Text("Company Display Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_company_name_input")
            )

            OutlinedTextField(
                value = portalTitle,
                onValueChange = { portalTitle = it.take(80) },
                label = { Text("Customer Portal & Header Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_portal_title_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = supportPhone,
                    onValueChange = { supportPhone = it.take(32) },
                    label = { Text("Support Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = supportEmail,
                    onValueChange = { supportEmail = it.take(96) },
                    label = { Text("Support Email") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = tagline,
                onValueChange = { tagline = it.take(100) },
                label = { Text("Executive Tagline / Slogan") },
                placeholder = { Text("e.g., Certified Residential & Commercial Pool Care") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_tagline_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = licenseNumber,
                    onValueChange = { licenseNumber = it.take(48) },
                    label = { Text("License / CPC #") },
                    placeholder = { Text("e.g., CPC1459821") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("branding_license_input")
                )
                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { websiteUrl = it.take(120) },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("branding_website_input")
                )
            }

            OutlinedTextField(
                value = officeAddress,
                onValueChange = { officeAddress = it.take(160) },
                label = { Text("Office / Mailing Address (Letterhead Footer)") },
                placeholder = { Text("Street, City, State ZIP") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_office_address_input")
            )

            // Logo Picker (Zero-Permission Android Photo Picker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        logoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("branding_pick_logo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = "Choose Company Logo",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (logoUrl.isBlank()) "Upload Company Logo" else "Change Company Logo")
                }

                if (logoUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { logoUrl = "" },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("branding_clear_logo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove Custom Logo",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Quick Color Palette Presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Brand Palettes",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BRAND_PALETTE_PRESETS.forEach { preset ->
                        val swatchColor = parseBrandingColorOrNull(preset.primaryHex) ?: MaterialTheme.colorScheme.primary
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(
                                width = if (primaryHex.equals(preset.primaryHex, ignoreCase = true)) 1.5.dp else 1.dp,
                                color = if (primaryHex.equals(preset.primaryHex, ignoreCase = true)) swatchColor else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    primaryHex = preset.primaryHex
                                    secondaryHex = preset.secondaryHex
                                    accentHex = preset.accentHex
                                    isCustomThemeEnabled = true
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                )
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Custom Hex Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HexColorInputField(
                    label = "Primary",
                    value = primaryHex,
                    onValueChange = { primaryHex = it.take(7) },
                    testTagName = "branding_primary_hex_input",
                    modifier = Modifier.weight(1f)
                )
                HexColorInputField(
                    label = "Secondary",
                    value = secondaryHex,
                    onValueChange = { secondaryHex = it.take(7) },
                    testTagName = "branding_secondary_hex_input",
                    modifier = Modifier.weight(1f)
                )
                HexColorInputField(
                    label = "Accent",
                    value = accentHex,
                    onValueChange = { accentHex = it.take(7) },
                    testTagName = "branding_accent_hex_input",
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isHexValid) {
                Text(
                    text = "Enter valid 6-digit hex colors (e.g. #0284C7).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Save & Reset Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onSaveBranding(
                            activeBranding.copy(
                                companyName = companyName.trim().ifBlank { "Rainbow Pools" },
                                customerPortalTitle = portalTitle.trim().ifBlank { "${companyName.trim()} Portal" },
                                supportPhone = supportPhone.trim(),
                                supportEmail = supportEmail.trim(),
                                tagline = tagline.trim(),
                                licenseNumber = licenseNumber.trim(),
                                websiteUrl = websiteUrl.trim(),
                                officeAddress = officeAddress.trim(),
                                logoUrl = logoUrl.trim(),
                                primaryColorHex = primaryHex.trim(),
                                secondaryColorHex = secondaryHex.trim(),
                                accentColorHex = accentHex.trim(),
                                isCustomThemeEnabled = isCustomThemeEnabled
                            )
                        )
                    },
                    enabled = companyName.isNotBlank() && isHexValid,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("branding_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Branding")
                }

                OutlinedButton(
                    onClick = onResetBranding,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("branding_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset Branding to Default",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset")
                }
            }
        }
    }

    if (showAddCompanyDialog) {
        AddCompanyTenantDialog(
            onDismiss = { showAddCompanyDialog = false },
            onConfirm = { newName, pHex, sHex, aHex ->
                showAddCompanyDialog = false
                onRegisterCompany(newName, pHex, sHex, aHex, true)
            }
        )
    }
}

@Composable
private fun HexColorInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val parsed = parseBrandingColorOrNull(value)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = parsed == null,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(parsed ?: Color.Gray)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
        },
        modifier = modifier.testTag(testTagName)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCompanyTenantDialog(
    onDismiss: () -> Unit,
    onConfirm: (companyName: String, primaryHex: String, secondaryHex: String, accentHex: String) -> Unit
) {
    var newCompanyName by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(BRAND_PALETTE_PRESETS[1]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AddBusiness,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Pool Service Company", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Creates an isolated multi-tenant workspace with separate customers, routes, technicians, reports, and white-label theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newCompanyName,
                    onValueChange = { newCompanyName = it.take(80) },
                    label = { Text("Company Name") },
                    placeholder = { Text("e.g., Blue Wave Commercial Pools") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_company_name_input")
                )
                Text(
                    text = "Starter Brand Palette",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BRAND_PALETTE_PRESETS.forEach { preset ->
                        val isSelected = preset == selectedPreset
                        val color = parseBrandingColorOrNull(preset.primaryHex) ?: MaterialTheme.colorScheme.primary
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        newCompanyName.trim(),
                        selectedPreset.primaryHex,
                        selectedPreset.secondaryHex,
                        selectedPreset.accentHex
                    )
                },
                enabled = newCompanyName.trim().length >= 2,
                modifier = Modifier.testTag("add_company_confirm_button")
            ) {
                Text("Create Workspace")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
