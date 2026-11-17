package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Customer
import com.example.data.model.WaterChemistryReading
import com.example.data.repository.WaterChemistryRepository
import com.example.util.ChemLevelStatus
import com.example.util.ChemicalCalculator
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

sealed interface WaterChemistryHistoryUiState {
    data object Loading : WaterChemistryHistoryUiState
    data class Success(val readings: List<WaterChemistryReading>) : WaterChemistryHistoryUiState
    data class Error(val message: String) : WaterChemistryHistoryUiState
}

sealed interface SaveChemistryState {
    data object Idle : SaveChemistryState
    data object Saving : SaveChemistryState
    data class Success(val readingId: String, val customerName: String) : SaveChemistryState
    data class Error(val message: String) : SaveChemistryState
}

class WaterChemistryViewModel(
    private val repository: WaterChemistryRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedCustomerId = MutableStateFlow<String?>(null)
    val selectedCustomerId: StateFlow<String?> = _selectedCustomerId.asStateFlow()

    private val _saveState = MutableStateFlow<SaveChemistryState>(SaveChemistryState.Idle)
    val saveState: StateFlow<SaveChemistryState> = _saveState.asStateFlow()

    fun setCustomerFilter(customerId: String?) {
        _selectedCustomerId.value = customerId
    }

    fun clearSaveState() {
        _saveState.value = SaveChemistryState.Idle
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val readingsState: StateFlow<WaterChemistryHistoryUiState> = _selectedCustomerId
        .flatMapLatest { customerId ->
            val flow = if (customerId.isNullOrBlank()) {
                repository.observeAllReadings(currentUserId)
            } else {
                repository.observeReadingsForCustomer(currentUserId, customerId)
            }
            flow.map<List<WaterChemistryReading>, WaterChemistryHistoryUiState> {
                WaterChemistryHistoryUiState.Success(it)
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing water chemistry readings", rootError)
                emit(
                    WaterChemistryHistoryUiState.Error(
                        rootError.localizedMessage ?: "Failed to load chemistry history"
                    )
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = WaterChemistryHistoryUiState.Loading
        )

    fun saveReading(
        customer: Customer,
        ph: Double,
        freeChlorine: Double,
        totalAlkalinity: Int,
        technicianName: String,
        notes: String
    ) {
        if (ph !in 0.0..14.0) {
            _saveState.value = SaveChemistryState.Error("pH must be between 0.0 and 14.0")
            return
        }
        if (freeChlorine !in 0.0..50.0) {
            _saveState.value = SaveChemistryState.Error("Free Chlorine must be between 0.0 and 50.0 ppm")
            return
        }
        if (totalAlkalinity !in 0..500) {
            _saveState.value = SaveChemistryState.Error("Total Alkalinity must be between 0 and 500 ppm")
            return
        }

        val phStatus = ChemicalCalculator.getPhStatus(ph)
        val clStatus = ChemicalCalculator.getChlorineStatus(freeChlorine)
        val alkStatus = ChemicalCalculator.getAlkalinityStatus(totalAlkalinity)
        val statusSummary = if (
            phStatus == ChemLevelStatus.BALANCED &&
            clStatus == ChemLevelStatus.BALANCED &&
            alkStatus == ChemLevelStatus.BALANCED
        ) {
            "Balanced"
        } else {
            val issues = buildList {
                if (phStatus != ChemLevelStatus.BALANCED) add("pH ${phStatus.name.lowercase()}")
                if (clStatus != ChemLevelStatus.BALANCED) add("Cl ${clStatus.name.lowercase()}")
                if (alkStatus != ChemLevelStatus.BALANCED) add("Alk ${alkStatus.name.lowercase()}")
            }
            "Adjust: ${issues.joinToString(", ")}"
        }

        viewModelScope.launch {
            _saveState.value = SaveChemistryState.Saving
            val reading = WaterChemistryReading(
                userId = currentUserId,
                customerId = customer.id,
                customerName = customer.name,
                poolGallons = customer.poolGallons,
                poolType = customer.poolType,
                ph = ph,
                freeChlorine = freeChlorine,
                totalAlkalinity = totalAlkalinity,
                technicianName = technicianName.ifBlank { "Field Technician" },
                notes = notes.trim(),
                statusSummary = statusSummary
            )
            val result = repository.saveReading(currentUserId, reading)
            result.onSuccess { docId ->
                _saveState.value = SaveChemistryState.Success(docId, customer.name)
            }.onFailure { err ->
                _saveState.value = SaveChemistryState.Error(
                    err.localizedMessage ?: "Could not save water chemistry reading to Firestore"
                )
            }
        }
    }

    fun deleteReading(readingId: String) {
        viewModelScope.launch {
            repository.deleteReading(currentUserId, readingId)
        }
    }

    private companion object {
        const val TAG = "WaterChemistryVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
