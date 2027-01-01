package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Technician
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.ExecutiveBrandCrest
import com.example.ui.components.ExecutiveLoginPalette
import com.example.ui.components.ExecutivePinVaultSection
import com.example.ui.components.ExecutiveSecurityFooter
import com.example.ui.components.ExecutiveWorkspaceSegmentedSwitch
import com.example.ui.components.executiveOceanBackdrop
import com.example.ui.components.getTechnicianInitials
import com.example.ui.components.getTechnicianVisualPalette
import com.example.ui.theme.BrandBodyFontFamily
import com.example.ui.theme.BrandDisplayFontFamily
import com.example.ui.theme.LocalAppThemeMode
import com.example.ui.theme.LocalCompanyBranding
import com.example.ui.theme.LocalIsDarkTheme

@Composable
fun TechnicianLoginScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val stripeConfig by viewModel.stripeConfig.collectAsState()
    val isTechnicianAuthenticated by viewModel.isTechnicianAuthenticated.collectAsState()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsState()
    val isDark = LocalIsDarkTheme.current
    val themeMode = LocalAppThemeMode.current
    val activeBranding = LocalCompanyBranding.current

    // 0 = Field Tech Portal, 1 = Admin & Dispatch Portal
    var selectedPortal by remember(isTechnicianAuthenticated, hasAdminAccess) {
        mutableIntStateOf(if (isTechnicianAuthenticated && hasAdminAccess) 1 else 0)
    }
    var showKeypad by remember { mutableStateOf(true) }
    var keypadResetNonce by remember { mutableIntStateOf(0) }
    var enteredPin by remember { mutableStateOf("") }
    var selectedTechForPin by remember { mutableStateOf<Technician?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedPinAttempts by remember { mutableIntStateOf(0) }
    var pinLockoutUntilMs by remember { mutableLongStateOf(0L) }

    val fieldTechs = remember(allTechnicians) {
        allTechnicians.filter { it.isActive && !it.isLead }
    }
    val adminTechs = remember(allTechnicians) {
        allTechnicians.filter { it.isActive && it.isLead }
    }

    val loginBrandTitle = remember(activeBranding.companyName) {
        if (activeBranding.companyName.equals("Rainbow Pools", ignoreCase = true)) {
            "Rainbow Pools Unlimited"
        } else {
            activeBranding.companyName.ifBlank { "Rainbow Pools Unlimited" }
        }
    }

    val portalAccent by animateColorAsState(
        targetValue = if (selectedPortal == 1) {
            ExecutiveLoginPalette.SovereignGold
        } else {
            ExecutiveLoginPalette.OceanCyan
        },
        animationSpec = tween(durationMillis = 260),
        label = "login_portal_accent"
    )

    BackHandler(enabled = isTechnicianAuthenticated) {
        if (!viewModel.navigateBack()) {
            viewModel.navigateTo(NavigationDestination.ROUTE)
        }
    }

    val contentInsetsModifier = if (isTechnicianAuthenticated) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    }

    val handlePinSubmit: suspend (String) -> String? = { pinAttempt ->
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMs) {
            val waitSec = ((pinLockoutUntilMs - now + 999L) / 1000L).coerceAtLeast(1L)
            "Too many failed PIN attempts. Wait ${waitSec}s and try again."
        } else {
            val ok = viewModel.loginWithPin(pinAttempt, triggerDoor = true)
            if (ok) {
                failedPinAttempts = 0
                pinLockoutUntilMs = 0L
                viewModel.navigateTo(NavigationDestination.ROUTE)
                null
            } else {
                failedPinAttempts += 1
                if (failedPinAttempts >= 5) {
                    pinLockoutUntilMs = System.currentTimeMillis() + 30_000L
                    failedPinAttempts = 0
                    "Too many failed PIN attempts. Wait 30s and try again."
                } else {
                    "Incorrect PIN. Try again."
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .executiveOceanBackdrop(portalAccent),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = contentInsetsModifier
                .widthIn(max = 460.dp)
                .testTag("intro_login_screen")
        ) {
            val isCompactHeight = maxHeight < 740.dp
            val needsScroll = when {
                isTechnicianAuthenticated && hasAdminAccess -> maxHeight < 710.dp
                isTechnicianAuthenticated -> maxHeight < 660.dp
                else -> maxHeight < 600.dp
            }
            val vGap = if (isCompactHeight) 10.dp else 14.dp

            if (showKeypad) {
                val keypadColumnModifier = if (needsScroll) {
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = if (isCompactHeight) 10.dp else 16.dp)
                }

                Column(
                    modifier = keypadColumnModifier,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isTechnicianAuthenticated) {
                        SwitchAccountTopBar(
                            currentTechName = currentTech.name,
                            onBack = {
                                if (!viewModel.navigateBack()) {
                                    viewModel.navigateTo(NavigationDestination.ROUTE)
                                }
                            },
                            onSignOut = {
                                selectedTechForPin = null
                                enteredPin = ""
                                errorMessage = null
                                keypadResetNonce += 1
                                showKeypad = true
                                viewModel.logoutTechnician()
                            }
                        )
                        Spacer(modifier = Modifier.height(vGap))
                    } else if (!needsScroll) {
                        Spacer(modifier = Modifier.weight(0.55f))
                    }

                    ExecutiveBrandCrest(
                        companyName = loginBrandTitle,
                        activeStatusBadge = if (isTechnicianAuthenticated) {
                            "Active: ${currentTech.name} • ${if (hasAdminAccess) "Admin" else currentTech.truckNumber.ifBlank { "Field Tech" }}"
                        } else {
                            null
                        },
                        accentColor = portalAccent,
                        compact = isCompactHeight || isTechnicianAuthenticated,
                        modifier = Modifier.testTag("tech_hero_card")
                    )

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

                    ExecutiveWorkspaceSegmentedSwitch(
                        selectedPortal = selectedPortal,
                        onSelectPortal = { portal ->
                            selectedPortal = portal
                            enteredPin = ""
                            errorMessage = null
                            keypadResetNonce += 1
                        }
                    )

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))

                    LoginModeHeaderRow(
                        label = if (selectedPortal == 1) "Admin PIN" else "Field Tech PIN",
                        showKeypad = true,
                        portalAccent = portalAccent,
                        onToggle = {
                            showKeypad = false
                            enteredPin = ""
                            errorMessage = null
                            keypadResetNonce += 1
                        }
                    )

                    if (!needsScroll) {
                        Spacer(modifier = Modifier.weight(0.45f))
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    ExecutivePinVaultSection(
                        resetNonce = keypadResetNonce,
                        subtitle = null,
                        accentColor = portalAccent,
                        compact = isCompactHeight || isTechnicianAuthenticated,
                        onSubmitPin = handlePinSubmit
                    )

                    if (isTechnicianAuthenticated && hasAdminAccess) {
                        Spacer(modifier = Modifier.height(vGap))
                        OutlinedButton(
                            onClick = { viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ExecutiveLoginPalette.SovereignGold.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = ExecutiveLoginPalette.SovereignGold
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manage_techs_admin_btn")
                        ) {
                            Text(
                                text = "Manage Technicians & PINs in Admin",
                                fontFamily = BrandBodyFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (!isTechnicianAuthenticated) {
                        if (!needsScroll) {
                            Spacer(modifier = Modifier.weight(0.5f))
                        } else {
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        ExecutiveSecurityFooter(companyName = loginBrandTitle)
                    } else if (!needsScroll) {
                        Spacer(modifier = Modifier.weight(0.35f))
                    }
                }
            } else {
                val displayedProfiles = if (selectedPortal == 0) fieldTechs else adminTechs
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isTechnicianAuthenticated) {
                        item(key = "auth_switch_topbar") {
                            SwitchAccountTopBar(
                                currentTechName = currentTech.name,
                                onBack = {
                                    if (!viewModel.navigateBack()) {
                                        viewModel.navigateTo(NavigationDestination.ROUTE)
                                    }
                                },
                                onSignOut = {
                                    selectedTechForPin = null
                                    enteredPin = ""
                                    errorMessage = null
                                    keypadResetNonce += 1
                                    showKeypad = true
                                    viewModel.logoutTechnician()
                                }
                            )
                        }
                    }

                    item(key = "executive_brand_crest") {
                        ExecutiveBrandCrest(
                            companyName = loginBrandTitle,
                            activeStatusBadge = if (isTechnicianAuthenticated) {
                                "Active: ${currentTech.name} • ${if (hasAdminAccess) "Admin" else currentTech.truckNumber.ifBlank { "Field Tech" }}"
                            } else {
                                null
                            },
                            accentColor = portalAccent,
                            compact = true,
                            modifier = Modifier.testTag("tech_hero_card")
                        )
                    }

                    item(key = "workspace_segmented_switch") {
                        ExecutiveWorkspaceSegmentedSwitch(
                            selectedPortal = selectedPortal,
                            onSelectPortal = { portal ->
                                selectedPortal = portal
                                enteredPin = ""
                                errorMessage = null
                                keypadResetNonce += 1
                            }
                        )
                    }

                    item(key = "mode_header_row") {
                        LoginModeHeaderRow(
                            label = if (selectedPortal == 0) "Field Technicians" else "Admin & Dispatch",
                            showKeypad = false,
                            portalAccent = portalAccent,
                            onToggle = {
                                showKeypad = true
                                enteredPin = ""
                                errorMessage = null
                                keypadResetNonce += 1
                            }
                        )
                    }

                    if (displayedProfiles.isEmpty()) {
                        item(key = "empty_profiles_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = ExecutiveLoginPalette.GlassSurface.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, ExecutiveLoginPalette.HairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = if (selectedPortal == 0) Icons.Default.Engineering else Icons.Default.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = portalAccent,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (selectedPortal == 0) "No field technicians found" else "No admin profile found",
                                        fontFamily = BrandDisplayFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ExecutiveLoginPalette.CrispWhite
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Use the PIN Keypad above to sign in directly.",
                                        fontFamily = BrandBodyFontFamily,
                                        fontSize = 12.5.sp,
                                        color = ExecutiveLoginPalette.SlateMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedProfiles, key = { it.id }) { tech ->
                            val isCurrent = isTechnicianAuthenticated && tech.id == currentTech.id
                            val palette = getTechnicianVisualPalette(tech, isDark, themeMode)
                            val initials = getTechnicianInitials(tech.name)

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isCurrent) {
                                    ExecutiveLoginPalette.GlassSurface.copy(alpha = 0.95f)
                                } else {
                                    ExecutiveLoginPalette.GlassSurface.copy(alpha = 0.68f)
                                },
                                border = BorderStroke(
                                    width = if (isCurrent) 1.5.dp else 1.dp,
                                    color = if (isCurrent) portalAccent else ExecutiveLoginPalette.HairlineBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        selectedTechForPin = tech
                                        enteredPin = ""
                                        errorMessage = null
                                    }
                                    .testTag("tech_profile_${tech.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palette.gradient)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (tech.isLead) ExecutiveLoginPalette.SovereignGold else Color.White.copy(alpha = 0.5f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials,
                                            fontFamily = BrandDisplayFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = tech.name,
                                                fontFamily = BrandDisplayFontFamily,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ExecutiveLoginPalette.CrispWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (tech.isLead) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    color = ExecutiveLoginPalette.SovereignGold,
                                                    shape = RoundedCornerShape(5.dp)
                                                ) {
                                                    Text(
                                                        text = "ADMIN",
                                                        fontFamily = BrandBodyFontFamily,
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        letterSpacing = 0.6.sp,
                                                        color = Color(0xFF0B1F42),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (tech.isLead) {
                                                "Dispatch, Accounts & Settings"
                                            } else {
                                                tech.truckNumber.ifBlank { "Field Route Tech" }
                                            },
                                            fontFamily = BrandBodyFontFamily,
                                            fontSize = 12.sp,
                                            color = ExecutiveLoginPalette.SlateMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        onClick = {
                                            selectedTechForPin = tech
                                            enteredPin = ""
                                            errorMessage = null
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrent) {
                                            portalAccent
                                        } else {
                                            Color.White.copy(alpha = 0.10f)
                                        },
                                        border = if (isCurrent) null else BorderStroke(1.dp, ExecutiveLoginPalette.HairlineBorder),
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 11.dp)
                                        ) {
                                            Text(
                                                text = if (isCurrent) "Active" else "Sign In",
                                                fontFamily = BrandBodyFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (isCurrent) Color(0xFF041126) else ExecutiveLoginPalette.CrispWhite,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = if (isCurrent) Color(0xFF041126) else portalAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isTechnicianAuthenticated && hasAdminAccess) {
                        item(key = "manage_techs_admin_item") {
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES) },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ExecutiveLoginPalette.SovereignGold.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ExecutiveLoginPalette.SovereignGold
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("manage_techs_admin_btn")
                            ) {
                                Text(
                                    text = "Manage Technicians & PINs in Admin",
                                    fontFamily = BrandBodyFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    if (!isTechnicianAuthenticated) {
                        item(key = "executive_security_footer") {
                            Spacer(modifier = Modifier.height(6.dp))
                            ExecutiveSecurityFooter(companyName = loginBrandTitle)
                        }
                    }
                }
            }
        }
    }

    // Executive PIN Verification Dialog when selecting a profile card
    selectedTechForPin?.let { tech ->
        val dialogAccent = if (tech.isLead) ExecutiveLoginPalette.SovereignGold else ExecutiveLoginPalette.OceanCyan
        AlertDialog(
            onDismissRequest = {
                selectedTechForPin = null
                enteredPin = ""
                errorMessage = null
            },
            containerColor = ExecutiveLoginPalette.GlassSurface,
            titleContentColor = ExecutiveLoginPalette.CrispWhite,
            textContentColor = ExecutiveLoginPalette.SlateLight,
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(dialogAccent.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            imageVector = if (tech.isLead) Icons.Default.AdminPanelSettings else Icons.Default.Lock,
                            contentDescription = null,
                            tint = dialogAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (tech.isLead) "Admin PIN Sign-In" else "Technician PIN",
                        fontFamily = BrandDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Enter 4-digit PIN for ${tech.name}",
                        fontFamily = BrandBodyFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ExecutiveLoginPalette.SlateLight
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = enteredPin,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                                enteredPin = it
                                errorMessage = null
                            }
                        },
                        label = { Text("4-Digit PIN", fontFamily = BrandBodyFontFamily) },
                        placeholder = { Text("••••") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = errorMessage != null,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = dialogAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                            focusedTextColor = ExecutiveLoginPalette.CrispWhite,
                            unfocusedTextColor = ExecutiveLoginPalette.CrispWhite,
                            focusedLabelColor = dialogAccent,
                            unfocusedLabelColor = ExecutiveLoginPalette.SlateMuted,
                            cursorColor = dialogAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tech_pin_input")
                    )
                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            fontFamily = BrandBodyFontFamily,
                            color = ExecutiveLoginPalette.ErrorCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val now = System.currentTimeMillis()
                        if (now < pinLockoutUntilMs) {
                            val waitSec = ((pinLockoutUntilMs - now + 999L) / 1000L).coerceAtLeast(1L)
                            errorMessage = "Too many failed PIN attempts. Wait ${waitSec}s and try again."
                            return@Button
                        }
                        val masterPin = stripeConfig?.masterPin?.trim()?.takeIf { it.isNotEmpty() } ?: "1234"
                        val isPinValid = if (tech.isLead) {
                            com.example.util.CredentialHasher.verifyPin(enteredPin, masterPin) ||
                                (tech.pin.trim().isNotBlank() && com.example.util.CredentialHasher.verifyPin(enteredPin, tech.pin))
                        } else {
                            com.example.util.CredentialHasher.verifyPin(enteredPin, tech.pin)
                        }
                        if (isPinValid) {
                            failedPinAttempts = 0
                            pinLockoutUntilMs = 0L
                            viewModel.triggerPortalDoor()
                            viewModel.setCurrentTechnician(tech)
                            if (!com.example.util.CredentialHasher.isHashed(tech.pin)) {
                                viewModel.saveTechnician(tech.copy(pin = enteredPin))
                            }
                            selectedTechForPin = null
                            enteredPin = ""
                            errorMessage = null
                            viewModel.navigateTo(NavigationDestination.ROUTE)
                        } else {
                            failedPinAttempts += 1
                            if (failedPinAttempts >= 3) {
                                pinLockoutUntilMs = System.currentTimeMillis() + 30_000L
                                failedPinAttempts = 0
                                errorMessage = "Too many failed PIN attempts. Wait 30s and try again."
                            } else {
                                errorMessage = "Incorrect PIN for ${tech.name}. Try again."
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = dialogAccent,
                        contentColor = Color(0xFF041126)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("verify_tech_pin_btn")
                ) {
                    Text(
                        text = "Sign In",
                        fontFamily = BrandDisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedTechForPin = null
                        enteredPin = ""
                        errorMessage = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ExecutiveLoginPalette.SlateMuted),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel", fontFamily = BrandBodyFontFamily, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun SwitchAccountTopBar(
    currentTechName: String,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("tech_login_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = ExecutiveLoginPalette.CrispWhite
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column {
                Text(
                    text = "Switch Profile",
                    fontFamily = BrandDisplayFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = ExecutiveLoginPalette.CrispWhite
                )
                Text(
                    text = "Signed in as $currentTechName",
                    fontFamily = BrandBodyFontFamily,
                    fontSize = 11.5.sp,
                    color = ExecutiveLoginPalette.SlateMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = ExecutiveLoginPalette.CrispWhite
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .height(42.dp)
                .testTag("tech_sign_out_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Sign Out",
                fontFamily = BrandBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun LoginModeHeaderRow(
    label: String,
    showKeypad: Boolean,
    portalAccent: Color,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = BrandDisplayFontFamily,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = ExecutiveLoginPalette.CrispWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(999.dp),
            color = Color.White.copy(alpha = 0.075f),
            border = BorderStroke(1.dp, ExecutiveLoginPalette.HairlineBorder),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("toggle_pin_keypad_btn")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = if (showKeypad) Icons.Default.Person else Icons.Default.Dialpad,
                    contentDescription = null,
                    tint = portalAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showKeypad) "Show Profiles" else "PIN Keypad",
                    fontFamily = BrandBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = ExecutiveLoginPalette.CrispWhite,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
