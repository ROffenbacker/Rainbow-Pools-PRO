package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.model.Customer
import com.example.data.model.WaterChemistryReading
import com.example.data.repository.WaterChemistryRepository
import com.example.ui.MainViewModel
import com.example.ui.SaveChemistryState
import com.example.ui.WaterChemistryHistoryUiState
import com.example.ui.WaterChemistryViewModel
import com.example.ui.theme.ChemBalanced
import com.example.ui.theme.ChemCritical
import com.example.ui.theme.ChemWarning
import com.example.util.ChemLevelStatus
import com.example.util.ChemicalCalculator
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaterChemistryInputScreen(
    mainViewModel: MainViewModel,
    currentUserId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onNavigateBack()
    }

    val waterChemViewModel: WaterChemistryViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                } as com.example.PoolApplication
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WaterChemistryViewModel(
                    repository = WaterChemistryRepository(
                        db = db,
                        localDao = app.database.waterChemistryDao(),
                        onLocalDataChanged = {
                            app.repository.updatePendingSyncCount()
                            app.repository.scheduleAutoBackup()
                        }
                    ),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val visibleCustomers by mainViewModel.visibleCustomers.collectAsStateWithLifecycle()
    val hasAdminAccess by mainViewModel.hasAdminAccess.collectAsStateWithLifecycle()
    val preselectedCustomer by mainViewModel.chemistryCustomer.collectAsStateWithLifecycle()
    val currentTech by mainViewModel.currentTechnician.collectAsStateWithLifecycle()
    val companyParams by mainViewModel.companyParameters.collectAsStateWithLifecycle()
    val readingsState by waterChemViewModel.readingsState.collectAsStateWithLifecycle()
    val saveState by waterChemViewModel.saveState.collectAsStateWithLifecycle()

    val activeCustomers = remember(visibleCustomers) {
        visibleCustomers.filter { it.isActive }.ifEmpty { visibleCustomers }
    }
    val allowedCustomerIds = remember(activeCustomers) {
        activeCustomers.map { it.id }.toSet()
    }
    val allowedPreselected = remember(preselectedCustomer, allowedCustomerIds, hasAdminAccess) {
        preselectedCustomer?.takeIf { hasAdminAccess || it.id in allowedCustomerIds }
    }

    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    var phText by rememberSaveable { mutableStateOf("7.4") }
    var chlorineText by rememberSaveable { mutableStateOf("3.0") }
    var alkalinityText by rememberSaveable { mutableStateOf("100") }
    var notesText by rememberSaveable { mutableStateOf("") }
    var showCustomerPickerDialog by remember { mutableStateOf(false) }

    // Sync initial or updated customer selection from MainViewModel
    LaunchedEffect(allowedPreselected, activeCustomers) {
        if (allowedPreselected != null) {
            selectedCustomerId = allowedPreselected.id
        } else if (selectedCustomerId == null || (selectedCustomerId !in allowedCustomerIds && !hasAdminAccess)) {
            selectedCustomerId = activeCustomers.firstOrNull()?.id
        }
    }

    val selectedCustomer = remember(selectedCustomerId, activeCustomers, allowedPreselected) {
        activeCustomers.find { it.id == selectedCustomerId }
            ?: allowedPreselected
            ?: activeCustomers.firstOrNull()
    }

    LaunchedEffect(selectedCustomer?.id) {
        waterChemViewModel.setCustomerFilter(selectedCustomer?.id)
    }

    // Notify main snackbar on save success/error and reset notes on success
    LaunchedEffect(saveState) {
        when (val state = saveState) {
            is SaveChemistryState.Success -> {
                notesText = ""
                mainViewModel.notifyWaterChemistrySaved(state.customerName)
            }
            else -> Unit
        }
    }

    val parsedPh = phText.toDoubleOrNull()
    val parsedChlorine = chlorineText.toDoubleOrNull()
    val parsedAlkalinity = alkalinityText.toIntOrNull()

    val phError = when {
        phText.isBlank() -> "Enter pH reading"
        parsedPh == null -> "Invalid number"
        parsedPh !in 0.0..14.0 -> "Range: 0.0 – 14.0"
        else -> null
    }
    val chlorineError = when {
        chlorineText.isBlank() -> "Enter chlorine ppm"
        parsedChlorine == null -> "Invalid number"
        parsedChlorine !in 0.0..50.0 -> "Range: 0.0 – 50.0 ppm"
        else -> null
    }
    val alkalinityError = when {
        alkalinityText.isBlank() -> "Enter alkalinity ppm"
        parsedAlkalinity == null -> "Whole number required"
        parsedAlkalinity !in 0..500 -> "Range: 0 – 500 ppm"
        else -> null
    }

    val effectivePh = (parsedPh ?: 7.4).coerceIn(0.0, 14.0)
    val effectiveChlorine = (parsedChlorine ?: 3.0).coerceIn(0.0, 50.0)
    val effectiveAlkalinity = (parsedAlkalinity ?: 100).coerceIn(0, 500)

    val phStatus = ChemicalCalculator.getPhStatus(effectivePh, companyParams.targetPh)
    val chlorineStatus = ChemicalCalculator.getChlorineStatus(effectiveChlorine, companyParams.targetChlorine)
    val alkalinityStatus = ChemicalCalculator.getAlkalinityStatus(effectiveAlkalinity, companyParams.targetAlkalinity)

    val dosagePreview = remember(selectedCustomer, effectivePh, effectiveChlorine, effectiveAlkalinity, companyParams) {
        val gallons = selectedCustomer?.poolGallons ?: 15000
        val isSalt = selectedCustomer?.poolType?.contains("Salt", ignoreCase = true) == true
        ChemicalCalculator.calculateDosage(
            gallons = gallons,
            freeChlorine = effectiveChlorine,
            pH = effectivePh,
            alkalinity = effectiveAlkalinity,
            saltPpm = if (isSalt) 3200 else 0,
            isSaltwater = isSalt,
            parameters = companyParams
        )
    }

    val isFormValid = selectedCustomer != null &&
        phError == null &&
        chlorineError == null &&
        alkalinityError == null

    if (showCustomerPickerDialog) {
        CustomerPickerDialog(
            customers = activeCustomers,
            selectedCustomerId = selectedCustomer?.id,
            onSelectCustomer = { chosen ->
                selectedCustomerId = chosen.id
                mainViewModel.selectChemistryCustomer(chosen)
                waterChemViewModel.clearSaveState()
                showCustomerPickerDialog = false
            },
            onDismiss = { showCustomerPickerDialog = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Water Chemistry Header + Customer Selector
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("water_chemistry_hero_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0B2562),
                                        Color(0xFF026AA7),
                                        Color(0xFF009CDE)
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        onClick = onNavigateBack,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("water_chemistry_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.water_chem_title),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.water_chem_subtitle),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFD4F4FC),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Science,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(22.dp)
                                    )
                                }
                            }

                            // Active Selected Customer Box
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF38BDF8).copy(alpha = 0.25f),
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Pool,
                                                    contentDescription = "Selected Customer Pool",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = selectedCustomer?.name
                                                    ?: stringResource(R.string.water_chem_select_customer),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (selectedCustomer != null) {
                                                    "${selectedCustomer.poolGallons} gal • ${selectedCustomer.poolType} • ${selectedCustomer.address}"
                                                } else {
                                                    stringResource(R.string.water_chem_select_customer_prompt)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFE0F7FA),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    FilledTonalButton(
                                        onClick = { showCustomerPickerDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("chemistry_select_customer_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SwapHoriz,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.water_chem_switch_customer),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Quick Customer Switcher Chips
            if (activeCustomers.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chemistry_customer_quick_row")
                    ) {
                        items(activeCustomers, key = { it.id }) { customer ->
                            val isSelected = selectedCustomer?.id == customer.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCustomerId = customer.id
                                    mainViewModel.selectChemistryCustomer(customer)
                                    waterChemViewModel.clearSaveState()
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = customer.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("chemistry_customer_chip_${customer.id}")
                            )
                        }
                    }
                }
            }

            // 3. Live Balance Overview & Dosage Guidance Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (dosagePreview.isWaterBalanced) {
                            ChemBalanced.copy(alpha = 0.08f)
                        } else {
                            ChemWarning.copy(alpha = 0.08f)
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (dosagePreview.isWaterBalanced) {
                            ChemBalanced.copy(alpha = 0.35f)
                        } else {
                            ChemWarning.copy(alpha = 0.40f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chemistry_balance_overview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (dosagePreview.isWaterBalanced) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.WaterDrop
                                    },
                                    contentDescription = null,
                                    tint = if (dosagePreview.isWaterBalanced) ChemBalanced else ChemWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = dosagePreview.summary,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricSummaryBadge(
                                label = "pH",
                                value = String.format(Locale.US, "%.1f", effectivePh),
                                status = phStatus,
                                modifier = Modifier.weight(1f)
                            )
                            MetricSummaryBadge(
                                label = "Chlorine",
                                value = "${String.format(Locale.US, "%.1f", effectiveChlorine)} ppm",
                                status = chlorineStatus,
                                modifier = Modifier.weight(1f)
                            )
                            MetricSummaryBadge(
                                label = "Alkalinity",
                                value = "$effectiveAlkalinity ppm",
                                status = alkalinityStatus,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!dosagePreview.isWaterBalanced && selectedCustomer != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Dosage Preview (${selectedCustomer.poolGallons} gal):",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (phStatus != ChemLevelStatus.BALANCED) {
                                        Text(
                                            text = "• ${dosagePreview.acidAdvice}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (chlorineStatus != ChemLevelStatus.BALANCED) {
                                        Text(
                                            text = "• ${dosagePreview.chlorineAdvice}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (alkalinityStatus != ChemLevelStatus.BALANCED) {
                                        Text(
                                            text = "• ${dosagePreview.alkalinityAdvice}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. pH Input Card
            item {
                ChemistryParameterInputCard(
                    title = stringResource(R.string.water_chem_ph_label),
                    idealRange = stringResource(R.string.water_chem_ph_hint),
                    valueText = phText,
                    onValueTextChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d{0,2}(\\.\\d{0,2})?$"))) {
                            phText = input
                            waterChemViewModel.clearSaveState()
                        }
                    },
                    onStepDown = {
                        val next = (((parsedPh ?: 7.4) - 0.1).coerceIn(0.0, 14.0) * 10.0).roundToInt() / 10.0
                        phText = String.format(Locale.US, "%.1f", next)
                        waterChemViewModel.clearSaveState()
                    },
                    onStepUp = {
                        val next = (((parsedPh ?: 7.4) + 0.1).coerceIn(0.0, 14.0) * 10.0).roundToInt() / 10.0
                        phText = String.format(Locale.US, "%.1f", next)
                        waterChemViewModel.clearSaveState()
                    },
                    presets = listOf("7.0", "7.2", "7.4", "7.6", "7.8", "8.0"),
                    onPresetSelected = { preset ->
                        phText = preset
                        waterChemViewModel.clearSaveState()
                    },
                    status = phStatus,
                    errorMessage = phError,
                    keyboardType = KeyboardType.Decimal,
                    unitSuffix = "pH",
                    inputTestTag = "chemistry_ph_input",
                    minusTestTag = "chemistry_ph_minus",
                    plusTestTag = "chemistry_ph_plus"
                )
            }

            // 5. Free Chlorine Input Card
            item {
                ChemistryParameterInputCard(
                    title = stringResource(R.string.water_chem_chlorine_label),
                    idealRange = stringResource(R.string.water_chem_chlorine_hint),
                    valueText = chlorineText,
                    onValueTextChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d{0,2}(\\.\\d{0,2})?$"))) {
                            chlorineText = input
                            waterChemViewModel.clearSaveState()
                        }
                    },
                    onStepDown = {
                        val next = (((parsedChlorine ?: 3.0) - 0.5).coerceIn(0.0, 50.0) * 10.0).roundToInt() / 10.0
                        chlorineText = String.format(Locale.US, "%.1f", next)
                        waterChemViewModel.clearSaveState()
                    },
                    onStepUp = {
                        val next = (((parsedChlorine ?: 3.0) + 0.5).coerceIn(0.0, 50.0) * 10.0).roundToInt() / 10.0
                        chlorineText = String.format(Locale.US, "%.1f", next)
                        waterChemViewModel.clearSaveState()
                    },
                    presets = listOf("0.5", "1.5", "3.0", "5.0", "10.0"),
                    onPresetSelected = { preset ->
                        chlorineText = preset
                        waterChemViewModel.clearSaveState()
                    },
                    status = chlorineStatus,
                    errorMessage = chlorineError,
                    keyboardType = KeyboardType.Decimal,
                    unitSuffix = "ppm",
                    inputTestTag = "chemistry_chlorine_input",
                    minusTestTag = "chemistry_chlorine_minus",
                    plusTestTag = "chemistry_chlorine_plus"
                )
            }

            // 6. Total Alkalinity Input Card
            item {
                ChemistryParameterInputCard(
                    title = stringResource(R.string.water_chem_alkalinity_label),
                    idealRange = stringResource(R.string.water_chem_alkalinity_hint),
                    valueText = alkalinityText,
                    onValueTextChange = { input ->
                        if (input.isEmpty() || (input.length <= 3 && input.all { it.isDigit() })) {
                            alkalinityText = input
                            waterChemViewModel.clearSaveState()
                        }
                    },
                    onStepDown = {
                        val next = ((parsedAlkalinity ?: 100) - 10).coerceIn(0, 500)
                        alkalinityText = next.toString()
                        waterChemViewModel.clearSaveState()
                    },
                    onStepUp = {
                        val next = ((parsedAlkalinity ?: 100) + 10).coerceIn(0, 500)
                        alkalinityText = next.toString()
                        waterChemViewModel.clearSaveState()
                    },
                    presets = listOf("60", "80", "100", "120", "140"),
                    onPresetSelected = { preset ->
                        alkalinityText = preset
                        waterChemViewModel.clearSaveState()
                    },
                    status = alkalinityStatus,
                    errorMessage = alkalinityError,
                    keyboardType = KeyboardType.Number,
                    unitSuffix = "ppm",
                    inputTestTag = "chemistry_alkalinity_input",
                    minusTestTag = "chemistry_alkalinity_minus",
                    plusTestTag = "chemistry_alkalinity_plus"
                )
            }

            // 7. Technician Notes & Save Button
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = notesText,
                            onValueChange = {
                                if (it.length <= 1000) {
                                    notesText = it
                                    waterChemViewModel.clearSaveState()
                                }
                            },
                            label = { Text(stringResource(R.string.water_chem_notes_label)) },
                            placeholder = { Text(stringResource(R.string.water_chem_notes_hint)) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chemistry_notes_input")
                        )

                        AnimatedVisibility(visible = saveState is SaveChemistryState.Success || saveState is SaveChemistryState.Error) {
                            when (val state = saveState) {
                                is SaveChemistryState.Success -> {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ChemBalanced.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, ChemBalanced.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chemistry_save_success_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CloudDone,
                                                contentDescription = null,
                                                tint = ChemBalanced,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Saved chemistry readings for ${state.customerName} to Firestore.",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                is SaveChemistryState.Error -> {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chemistry_save_error_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = state.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }

                        Button(
                            onClick = {
                                val customer = selectedCustomer ?: return@Button
                                val ph = parsedPh ?: return@Button
                                val cl = parsedChlorine ?: return@Button
                                val alk = parsedAlkalinity ?: return@Button
                                waterChemViewModel.saveReading(
                                    customer = customer,
                                    ph = ph,
                                    freeChlorine = cl,
                                    totalAlkalinity = alk,
                                    technicianName = currentTech.name,
                                    notes = notesText
                                )
                            },
                            enabled = isFormValid && saveState !is SaveChemistryState.Saving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("chemistry_save_button")
                        ) {
                            if (saveState is SaveChemistryState.Saving) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.water_chem_saving),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.water_chem_save_button),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            // 8. Real-Time Firestore History Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedCustomer != null) {
                            "${stringResource(R.string.water_chem_history_title)} • ${selectedCustomer.name}"
                        } else {
                            stringResource(R.string.water_chem_history_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 9. History List / Loading / Error / Empty States
            when (val historyState = readingsState) {
                is WaterChemistryHistoryUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is WaterChemistryHistoryUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chemistry_history_error")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = historyState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
                is WaterChemistryHistoryUiState.Success -> {
                    val scopedReadings = if (hasAdminAccess) {
                        historyState.readings
                    } else {
                        historyState.readings.filter { it.customerId in allowedCustomerIds }
                    }
                    if (scopedReadings.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chemistry_history_empty")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Science,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.water_chem_no_readings),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(scopedReadings, key = { it.id }) { reading ->
                            SavedWaterChemistryReadingCard(
                                reading = reading,
                                onDelete = { waterChemViewModel.deleteReading(reading.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricSummaryBadge(
    label: String,
    value: String,
    status: ChemLevelStatus,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (status) {
        ChemLevelStatus.BALANCED -> ChemBalanced
        ChemLevelStatus.LOW -> ChemWarning
        ChemLevelStatus.HIGH -> ChemCritical
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = status.name,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChemistryParameterInputCard(
    title: String,
    idealRange: String,
    valueText: String,
    onValueTextChange: (String) -> Unit,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit,
    presets: List<String>,
    onPresetSelected: (String) -> Unit,
    status: ChemLevelStatus,
    errorMessage: String?,
    keyboardType: KeyboardType,
    unitSuffix: String,
    inputTestTag: String,
    minusTestTag: String,
    plusTestTag: String
) {
    val statusColor = when (status) {
        ChemLevelStatus.BALANCED -> ChemBalanced
        ChemLevelStatus.LOW -> ChemWarning
        ChemLevelStatus.HIGH -> ChemCritical
    }

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = idealRange,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = status.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onStepDown,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(minusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Decrease $title"
                    )
                }

                OutlinedTextField(
                    value = valueText,
                    onValueChange = onValueTextChange,
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it) } },
                    suffix = { Text(unitSuffix, fontWeight = FontWeight.SemiBold) },
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(inputTestTag)
                )

                FilledTonalIconButton(
                    onClick = onStepUp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(plusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Increase $title"
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { preset ->
                    val selected = valueText == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onPresetSelected(preset) },
                        label = {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedWaterChemistryReadingCard(
    reading: WaterChemistryReading,
    onDelete: () -> Unit
) {
    val displayTimestamp = reading.updatedAt ?: reading.createdAt ?: Timestamp.now()
    val formattedDate = remember(displayTimestamp) {
        val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.US)
        formatter.format(displayTimestamp.toDate())
    }
    val isBalanced = reading.statusSummary.equals("Balanced", ignoreCase = true)
    val accentColor = if (isBalanced) ChemBalanced else ChemWarning

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_chemistry_card_${reading.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reading.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$formattedDate • ${reading.technicianName.ifBlank { "Technician" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = reading.statusSummary.ifBlank { "Logged" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chemistry_delete_${reading.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete reading",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadingValuePill(
                    label = "pH",
                    value = String.format(Locale.US, "%.1f", reading.ph),
                    modifier = Modifier.weight(1f)
                )
                ReadingValuePill(
                    label = "Free Cl",
                    value = "${String.format(Locale.US, "%.1f", reading.freeChlorine)} ppm",
                    modifier = Modifier.weight(1f)
                )
                ReadingValuePill(
                    label = "Alkalinity",
                    value = "${reading.totalAlkalinity} ppm",
                    modifier = Modifier.weight(1f)
                )
            }

            if (reading.notes.isNotBlank()) {
                Text(
                    text = reading.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReadingValuePill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CustomerPickerDialog(
    customers: List<Customer>,
    selectedCustomerId: String?,
    onSelectCustomer: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(customers, query) {
        if (query.isBlank()) {
            customers
        } else {
            customers.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.address.contains(query, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("chemistry_customer_picker_dialog"),
        title = {
            Text(
                text = stringResource(R.string.water_chem_select_customer),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    placeholder = { Text("Search customer or address...") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chemistry_customer_search_input")
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { customer ->
                        val isSelected = customer.id == selectedCustomerId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCustomer(customer) }
                                .testTag("chemistry_picker_item_${customer.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = customer.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${customer.poolGallons} gal • ${customer.poolType} • ${customer.address}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
