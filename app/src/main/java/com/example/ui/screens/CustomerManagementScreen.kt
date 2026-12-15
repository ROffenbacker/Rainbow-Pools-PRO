package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.PoolApplication
import com.example.R
import com.example.data.model.Customer
import com.example.data.model.FirestoreCustomer
import com.example.data.model.Technician
import com.example.data.repository.FirestoreCustomerRepository
import com.example.ui.ClientStatusFilter
import com.example.ui.CustomerManagementUiState
import com.example.ui.CustomerManagementViewModel
import com.example.ui.CustomerMutationState
import com.example.ui.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

private val ADMIN_DAY_FILTERS = listOf("ALL", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@Composable
fun CustomerManagementScreen(
    mainViewModel: MainViewModel,
    currentUserId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onNavigateBack()
    }

    val customerViewModel: CustomerManagementViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                } as PoolApplication
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CustomerManagementViewModel(
                    repository = FirestoreCustomerRepository(
                        db = db,
                        localDao = app.database.customerDao(),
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

    val uiState by customerViewModel.customersState.collectAsStateWithLifecycle()
    val mutationState by customerViewModel.mutationState.collectAsStateWithLifecycle()
    val allTechnicians by mainViewModel.allTechnicians.collectAsStateWithLifecycle()
    val localCustomers by mainViewModel.allCustomers.collectAsStateWithLifecycle()

    LaunchedEffect(mutationState) {
        when (val state = mutationState) {
            is CustomerMutationState.Success -> {
                mainViewModel.notifyCustomerManagementMessage(state.message, isError = false)
                customerViewModel.clearMutationState()
            }
            is CustomerMutationState.Error -> {
                mainViewModel.notifyCustomerManagementMessage(state.message, isError = true)
                customerViewModel.clearMutationState()
            }
            else -> Unit
        }
    }

    val activeTechnicians = remember(allTechnicians) { allTechnicians.filter { it.isActive } }

    CustomerManagementContent(
        uiState = uiState,
        isMutating = mutationState is CustomerMutationState.Saving,
        technicians = activeTechnicians,
        localFallbackCustomers = localCustomers,
        onNavigateBack = onNavigateBack,
        onRetry = { customerViewModel.retry() },
        onAddCustomer = { customerViewModel.addCustomer(it) },
        onUpdateCustomer = { customerViewModel.updateCustomer(it) },
        onToggleActive = { customerViewModel.toggleCustomerActive(it) },
        onDeleteCustomer = { customerViewModel.deleteCustomer(it) },
        onImportLocalCustomers = { customerViewModel.importLocalCustomers(localCustomers) },
        modifier = modifier
    )
}

@Composable
fun CustomerManagementContent(
    uiState: CustomerManagementUiState,
    isMutating: Boolean,
    technicians: List<Technician>,
    localFallbackCustomers: List<Customer>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    onAddCustomer: (FirestoreCustomer) -> Unit,
    onUpdateCustomer: (FirestoreCustomer) -> Unit,
    onToggleActive: (FirestoreCustomer) -> Unit,
    onDeleteCustomer: (FirestoreCustomer) -> Unit,
    onImportLocalCustomers: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf(ClientStatusFilter.ALL) }
    var dayFilter by rememberSaveable { mutableStateOf("ALL") }
    val focusManager = LocalFocusManager.current
    val screenContext = LocalContext.current
    val adminVoiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                searchQuery = spoken
            }
        }
    }

    val successCustomers = (uiState as? CustomerManagementUiState.Success)?.customers
    val indexedAdminCustomers = remember(successCustomers) {
        successCustomers?.map { client ->
            val fields = buildCustomerSearchFields(
                name = client.name,
                address = client.address,
                phone = client.phone,
                email = client.email,
                assignedTechnician = client.assignedTechnician,
                gateCode = client.gateCode,
                notes = client.notes,
                poolType = client.poolType,
                serviceDayOfWeek = client.serviceDayOfWeek,
                monthlyRate = client.monthlyRate
            )
            Triple(client, fields, client.serviceDayOfWeek.lowercase())
        }.orEmpty()
    }
    val filteredAdminCustomers = remember(indexedAdminCustomers, searchQuery, statusFilter, dayFilter) {
        if (indexedAdminCustomers.isEmpty()) return@remember emptyList()
        val hasQuery = searchQuery.isNotBlank()
        val dayTarget = if (dayFilter == "ALL") "" else dayFilter.lowercase()
        val scored = ArrayList<Pair<Int, FirestoreCustomer>>(indexedAdminCustomers.size)
        for ((client, fields, dayLower) in indexedAdminCustomers) {
            val matchesStatus = when (statusFilter) {
                ClientStatusFilter.ALL -> true
                ClientStatusFilter.ACTIVE -> client.isActive
                ClientStatusFilter.INACTIVE -> !client.isActive
            }
            if (!matchesStatus) continue
            if (dayTarget.isNotEmpty() && dayLower != dayTarget) continue
            val score = if (hasQuery) scoreCustomerSearch(fields, searchQuery) else 0
            if (score >= 0) {
                scored.add(score to client)
            }
        }
        if (hasQuery && scored.size > 1) {
            scored.sortWith(compareBy<Pair<Int, FirestoreCustomer>> { it.first }.thenBy { it.second.name.lowercase() })
        }
        scored.map { it.second }
    }

    var showFormDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<FirestoreCustomer?>(null) }
    var deletingCustomer by remember { mutableStateOf<FirestoreCustomer?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("customer_management_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "admin_header") {
                AdminCustomerHeaderCard(
                    customers = (uiState as? CustomerManagementUiState.Success)?.customers.orEmpty(),
                    onNavigateBack = onNavigateBack
                )
            }

            item(key = "admin_search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.cust_mgmt_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("admin_customer_search_clear")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak customer name, #gate, or filter")
                                        }
                                        adminVoiceSearchLauncher.launch(intent)
                                    }.onFailure {
                                        Toast.makeText(screenContext, "Voice search not available on this device", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("admin_customer_search_voice")
                            ) {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = "Voice search",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_customer_search")
                )
            }

            item(key = "admin_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(ClientStatusFilter.entries) { filter ->
                        FilterChip(
                            selected = statusFilter == filter,
                            onClick = { statusFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("admin_status_filter_${filter.name.lowercase()}")
                        )
                    }
                    items(ADMIN_DAY_FILTERS) { day ->
                        FilterChip(
                            selected = dayFilter == day,
                            onClick = { dayFilter = day },
                            label = { Text(if (day == "ALL") "All Days" else day.take(3)) },
                            modifier = Modifier.testTag("admin_day_filter_${day.lowercase()}")
                        )
                    }
                }
            }

            when (uiState) {
                is CustomerManagementUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                                .testTag("admin_customer_loading"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Loading clients from Cloud Firestore...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is CustomerManagementUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_customer_error_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Firestore Client Sync Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onRetry,
                                    modifier = Modifier.testTag("admin_customer_retry_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Firestore Sync")
                                }
                            }
                        }
                    }
                }

                is CustomerManagementUiState.Success -> {
                    val filtered = filteredAdminCustomers

                    val hasActiveFilters = searchQuery.isNotBlank() ||
                        statusFilter != ClientStatusFilter.ALL ||
                        dayFilter != "ALL"

                    if (filtered.isEmpty()) {
                        item(key = "admin_empty_card") {
                            AdminEmptyClientsCard(
                                hasCloudRecords = uiState.customers.isNotEmpty(),
                                localCount = localFallbackCustomers.size,
                                isMutating = isMutating,
                                onAddNew = {
                                    editingCustomer = null
                                    showFormDialog = true
                                },
                                onImportLocal = onImportLocalCustomers,
                                onClearFilters = if (uiState.customers.isNotEmpty() && hasActiveFilters) {
                                    {
                                        searchQuery = ""
                                        statusFilter = ClientStatusFilter.ALL
                                        dayFilter = "ALL"
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    } else {
                        item(key = "admin_count") {
                            Text(
                                text = "Showing ${filtered.size} of ${uiState.customers.size} Client(s)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("admin_customer_count_label")
                            )
                        }
                        items(filtered, key = { it.id }) { client ->
                            AdminClientCard(
                                customer = client,
                                onEdit = {
                                    editingCustomer = client
                                    showFormDialog = true
                                },
                                onToggleActive = { onToggleActive(client) },
                                onDelete = { deletingCustomer = client }
                            )
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingCustomer = null
                showFormDialog = true
            },
            icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
            text = { Text(stringResource(R.string.cust_mgmt_add_button), fontWeight = FontWeight.Bold) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("admin_add_customer_fab")
        )
    }

    if (showFormDialog) {
        AdminCustomerFormDialog(
            initialCustomer = editingCustomer,
            technicians = technicians,
            isSaving = isMutating,
            onDismiss = {
                showFormDialog = false
                editingCustomer = null
            },
            onSave = { updated ->
                if (editingCustomer == null) {
                    onAddCustomer(updated)
                } else {
                    onUpdateCustomer(updated)
                }
                showFormDialog = false
                editingCustomer = null
            }
        )
    }

    deletingCustomer?.let { target ->
        AdminDeleteCustomerDialog(
            customer = target,
            isDeleting = isMutating,
            onDismiss = { deletingCustomer = null },
            onConfirmDelete = {
                onDeleteCustomer(target)
                deletingCustomer = null
            }
        )
    }
}

@Composable
private fun AdminCustomerHeaderCard(
    customers: List<FirestoreCustomer>,
    onNavigateBack: () -> Unit
) {
    val activeCount = remember(customers) { customers.count { it.isActive } }
    val monthlyRevenue = remember(customers) {
        customers.filter { it.isActive }.sumOf { it.monthlyRate }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                            .testTag("admin_customer_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Admin",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.cust_mgmt_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.cust_mgmt_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = "Cloud Firestore Connected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Firestore",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminKpiPill(
                    label = "Total",
                    value = customers.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminKpiPill(
                    label = "Active",
                    value = activeCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminKpiPill(
                    label = "Monthly MRR",
                    value = "$${monthlyRevenue.toInt()}",
                    modifier = Modifier.weight(1.2f)
                )
            }
        }
    }
}

@Composable
private fun AdminKpiPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminClientCard(
    customer: FirestoreCustomer,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    val updatedLabel = remember(customer.updatedAt, customer.createdAt) {
        val ts = customer.updatedAt ?: customer.createdAt
        if (ts != null) "Synced ${dateFormatter.format(ts.toDate())}" else "Firestore Profile"
    }
    val initials = remember(customer.name) {
        getCustomerInitials(customer.name)
    }
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val visualTheme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons, isDark, themeMode) {
        buildCustomerVisualTheme(
            keySeed = customer.id.ifBlank { "${customer.name}_${customer.address}" },
            poolType = customer.poolType,
            surfaceType = customer.surfaceType,
            poolGallons = customer.poolGallons,
            isDark = isDark,
            themeMode = themeMode
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (customer.isActive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (customer.isActive) 8.dp else 3.dp),
        border = BorderStroke(
            width = if (customer.isActive) 2.5.dp else 1.75.dp,
            color = if (customer.isActive) {
                visualTheme.borderColor.copy(alpha = if (isDark) 0.88f else 0.92f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_customer_card_${customer.id}")
    ) {
        Column(
            modifier = if (customer.isActive) {
                Modifier.background(
                    Brush.verticalGradient(listOf(visualTheme.cardTint, MaterialTheme.colorScheme.surface))
                )
            } else {
                Modifier
            }
        ) {
            // Signature Aquatic Gradient Header Band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (customer.isActive) {
                            visualTheme.gradient
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF475569), Color(0xFF64748B)))
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.2f),
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initials,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (customer.isActive) Color(0xFFF5BD02) else Color.White.copy(alpha = 0.92f)
                        ) {
                            Text(
                                text = "$${customer.monthlyRate.toInt()}/mo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = if (customer.isActive) Color(0xFF0B2562) else Color(0xFF334155),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = Color.White.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = customer.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Crisp Header-to-Body Accent Rule
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        if (customer.isActive) {
                            Brush.horizontalGradient(
                                listOf(visualTheme.accentStripe, Color(0xFFF5BD02), visualTheme.accentStripe)
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF64748B), Color(0xFF94A3B8)))
                        }
                    )
            )

            Column(modifier = Modifier.padding(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.25.dp,
                        if (customer.isActive) {
                            visualTheme.borderColor.copy(alpha = if (isDark) 0.48f else 0.42f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        }
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = visualTheme.lightContainer
                        ) {
                            Text(
                                text = "${customer.serviceDayOfWeek} • ${customer.assignedTechnician}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = visualTheme.onContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        MetadataChip("${"%,d".format(customer.poolGallons)} gal • ${customer.poolType} (${customer.surfaceType})")
                        MetadataChip(if (customer.isActive) "Active" else "Paused")
                        MetadataChip(updatedLabel)
                    }
                }

                if (customer.phone.isNotBlank() || customer.email.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (customer.phone.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = visualTheme.onContainer
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = customer.phone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (customer.email.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = visualTheme.onContainer
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = customer.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = (if (customer.isActive) visualTheme.borderColor else MaterialTheme.colorScheme.outline).copy(
                        alpha = if (isDark) 0.28f else 0.22f
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_customer_btn_${customer.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Edit", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = onToggleActive,
                        border = BorderStroke(1.25.dp, visualTheme.borderColor.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_active_btn_${customer.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (customer.isActive) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (customer.isActive) "Pause" else "Activate",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedButton(
                        onClick = onDelete,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .width(48.dp)
                            .height(48.dp)
                            .testTag("delete_customer_btn_${customer.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete ${customer.name}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataChip(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AdminEmptyClientsCard(
    hasCloudRecords: Boolean,
    localCount: Int,
    isMutating: Boolean,
    onAddNew: () -> Unit,
    onImportLocal: () -> Unit,
    onClearFilters: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_empty_clients_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Pool,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (hasCloudRecords) "No Matching Clients" else stringResource(R.string.cust_mgmt_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasCloudRecords) {
                    "Try adjusting your search query, active filter, or route day chip."
                } else {
                    "Add a new client directly to Cloud Firestore or import your existing local route accounts."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (onClearFilters != null) {
                OutlinedButton(
                    onClick = onClearFilters,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_clear_search_filters_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Search & Filters")
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            Button(
                onClick = onAddNew,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_empty_add_client_btn")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cust_mgmt_add_button))
            }
            if (!hasCloudRecords && localCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onImportLocal,
                    enabled = !isMutating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_sync_local_customers_btn")
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload $localCount Local Account(s) to Firestore")
                }
            }
        }
    }
}
