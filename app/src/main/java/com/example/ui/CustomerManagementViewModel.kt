package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Customer
import com.example.data.model.FirestoreCustomer
import com.example.data.repository.FirestoreCustomerRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

sealed interface CustomerManagementUiState {
    data object Loading : CustomerManagementUiState
    data class Success(val customers: List<FirestoreCustomer>) : CustomerManagementUiState
    data class Error(val message: String) : CustomerManagementUiState
}

sealed interface CustomerMutationState {
    data object Idle : CustomerMutationState
    data object Saving : CustomerMutationState
    data class Success(val message: String) : CustomerMutationState
    data class Error(val message: String) : CustomerMutationState
}

enum class ClientStatusFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    INACTIVE("Inactive")
}

class CustomerManagementViewModel(
    private val repository: FirestoreCustomerRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _retryTrigger = MutableStateFlow(0)

    private val _mutationState = MutableStateFlow<CustomerMutationState>(CustomerMutationState.Idle)
    val mutationState: StateFlow<CustomerMutationState> = _mutationState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val customersState: StateFlow<CustomerManagementUiState> = _retryTrigger
        .flatMapLatest {
            repository.observeCustomers(currentUserId)
                .map<List<FirestoreCustomer>, CustomerManagementUiState> { customers ->
                    CustomerManagementUiState.Success(customers)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing Firestore customers", rootError)
                    emit(
                        CustomerManagementUiState.Error(
                            rootError.localizedMessage ?: "Failed to load clients from Firestore"
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CustomerManagementUiState.Loading
        )

    private val storageLabel: String
        get() = if (currentUserId.isBlank()) "local database" else "Cloud Firestore"

    fun retry() {
        _retryTrigger.value += 1
    }

    fun clearMutationState() {
        _mutationState.value = CustomerMutationState.Idle
    }

    private suspend fun resolveCustomerCoordinates(customer: FirestoreCustomer): FirestoreCustomer {
        val cleanAddress = com.example.util.AddressAutocompleteService.sanitizeAddress(customer.address)
        val needsGeocode = cleanAddress.isNotBlank() &&
            com.example.util.AddressAutocompleteService.isMissingOrDefaultCoordinate(customer.latitude, customer.longitude)
        if (!needsGeocode) {
            return if (cleanAddress != customer.address) customer.copy(address = cleanAddress) else customer
        }
        val geocoded = runCatching {
            com.example.util.AddressAutocompleteService.geocodeAddress(cleanAddress)
        }.getOrNull()
        return customer.copy(
            address = cleanAddress.ifBlank { customer.address.trim() },
            latitude = geocoded?.latitude ?: if (customer.latitude != 0.0) customer.latitude else com.example.util.AddressAutocompleteService.DEFAULT_BIAS_LAT,
            longitude = geocoded?.longitude ?: if (customer.longitude != 0.0) customer.longitude else com.example.util.AddressAutocompleteService.DEFAULT_BIAS_LON
        )
    }

    fun addCustomer(customer: FirestoreCustomer) {
        viewModelScope.launch {
            _mutationState.value = CustomerMutationState.Saving
            val resolved = resolveCustomerCoordinates(customer)
            repository.addCustomer(currentUserId, resolved)
                .onSuccess {
                    _mutationState.value = CustomerMutationState.Success(
                        "Added ${resolved.name.trim()} to $storageLabel"
                    )
                }
                .onFailure { error ->
                    _mutationState.value = CustomerMutationState.Error(
                        error.localizedMessage ?: "Failed to add client to $storageLabel"
                    )
                }
        }
    }

    fun updateCustomer(customer: FirestoreCustomer) {
        viewModelScope.launch {
            _mutationState.value = CustomerMutationState.Saving
            val resolved = resolveCustomerCoordinates(customer)
            repository.updateCustomer(currentUserId, resolved)
                .onSuccess {
                    _mutationState.value = CustomerMutationState.Success(
                        "Updated ${resolved.name.trim()} in $storageLabel"
                    )
                }
                .onFailure { error ->
                    _mutationState.value = CustomerMutationState.Error(
                        error.localizedMessage ?: "Failed to update client in $storageLabel"
                    )
                }
        }
    }

    fun toggleCustomerActive(customer: FirestoreCustomer) {
        val nextActive = !customer.isActive
        viewModelScope.launch {
            _mutationState.value = CustomerMutationState.Saving
            repository.updateCustomer(currentUserId, customer.copy(isActive = nextActive))
                .onSuccess {
                    val statusLabel = if (nextActive) "activated" else "paused"
                    _mutationState.value = CustomerMutationState.Success(
                        "${customer.name} $statusLabel in $storageLabel"
                    )
                }
                .onFailure { error ->
                    _mutationState.value = CustomerMutationState.Error(
                        error.localizedMessage ?: "Failed to update client status"
                    )
                }
        }
    }

    fun deleteCustomer(customer: FirestoreCustomer) {
        viewModelScope.launch {
            _mutationState.value = CustomerMutationState.Saving
            repository.deleteCustomer(currentUserId, customer.id)
                .onSuccess {
                    _mutationState.value = CustomerMutationState.Success(
                        "Deleted ${customer.name} from $storageLabel"
                    )
                }
                .onFailure { error ->
                    _mutationState.value = CustomerMutationState.Error(
                        error.localizedMessage ?: "Failed to delete client from $storageLabel"
                    )
                }
        }
    }

    fun importLocalCustomers(localCustomers: List<Customer>) {
        if (localCustomers.isEmpty()) return
        viewModelScope.launch {
            _mutationState.value = CustomerMutationState.Saving
            repository.importLocalCustomers(currentUserId, localCustomers)
                .onSuccess { count ->
                    _mutationState.value = CustomerMutationState.Success(
                        "Synced $count client profile(s) to Cloud Firestore"
                    )
                }
                .onFailure { error ->
                    _mutationState.value = CustomerMutationState.Error(
                        error.localizedMessage ?: "Failed to sync local accounts to Firestore"
                    )
                }
        }
    }

    private companion object {
        const val TAG = "CustomerManagementVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
