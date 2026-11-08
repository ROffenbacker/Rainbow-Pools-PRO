package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PoolApplication
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.repository.SyncInfo
import com.example.util.ChemicalCalculator
import com.example.util.ChemicalDosagePlan
import com.example.util.RouteOptimizationResult
import com.example.util.RouteOptimizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class NavigationDestination {
    ROUTE,
    CUSTOMERS,
    SERVICE,
    INVOICES,
    PORTAL,
    SETTINGS
}

data class UiMessage(
    val message: String,
    val isError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as PoolApplication).repository
    private val notificationHelper = (application as PoolApplication).notificationHelper

    // Navigation
    private val _currentDestination = MutableStateFlow(NavigationDestination.ROUTE)
    val currentDestination: StateFlow<NavigationDestination> = _currentDestination.asStateFlow()

    fun navigateTo(destination: NavigationDestination) {
        _currentDestination.value = destination
    }

    // Active Route Day
    private val _selectedDay = MutableStateFlow("Monday")
    val selectedDay: StateFlow<String> = _selectedDay.asStateFlow()

    fun setSelectedDay(day: String) {
        _selectedDay.value = day
    }

    // Biometric Security Lock
    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    fun setAppLocked(locked: Boolean) {
        _isAppLocked.value = locked
    }

    // Sync info
    val syncInfo: StateFlow<SyncInfo> = repository.syncInfo

    // Customers
    val allCustomers: StateFlow<List<Customer>> = repository.getAllCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Stops for selected day
    private val _todayStops = MutableStateFlow<List<RouteStop>>(emptyList())
    val todayStops: StateFlow<List<RouteStop>> = _todayStops.asStateFlow()

    // Route Optimization
    private val _optimizedRouteResult = MutableStateFlow<RouteOptimizationResult?>(null)
    val optimizedRouteResult: StateFlow<RouteOptimizationResult?> = _optimizedRouteResult.asStateFlow()

    private val _isOptimizing = MutableStateFlow(false)
    val isOptimizing: StateFlow<Boolean> = _isOptimizing.asStateFlow()

    // Current Technician Location (Phoenix Depot default)
    var currentTechLat: Double = 33.4484
    var currentTechLon: Double = -112.0740

    // Selected Customer for detail or service
    private val _selectedCustomer = MutableStateFlow<Customer?>(null)
    val selectedCustomer: StateFlow<Customer?> = _selectedCustomer.asStateFlow()

    fun selectCustomer(customer: Customer?) {
        _selectedCustomer.value = customer
    }

    // Customer Portal
    private val _activePortalCustomer = MutableStateFlow<Customer?>(null)
    val activePortalCustomer: StateFlow<Customer?> = _activePortalCustomer.asStateFlow()

    fun openCustomerPortal(customer: Customer) {
        _activePortalCustomer.value = customer
        _currentDestination.value = NavigationDestination.PORTAL
    }

    fun setPortalCustomer(customer: Customer?) {
        _activePortalCustomer.value = customer
    }

    // Invoices & Stripe
    val allInvoices: StateFlow<List<Invoice>> = repository.getAllInvoices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stripeConfig: StateFlow<StripeConfig?> = repository.getStripeConfig()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Service Reports
    val allReports: StateFlow<List<ServiceReport>> = repository.getAllServiceReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Service Report Draft
    private val _activeReportCustomer = MutableStateFlow<Customer?>(null)
    val activeReportCustomer: StateFlow<Customer?> = _activeReportCustomer.asStateFlow()

    // Service Readings
    var freeChlorine = MutableStateFlow(3.0)
    var totalChlorine = MutableStateFlow(3.0)
    var phLevel = MutableStateFlow(7.4)
    var alkalinity = MutableStateFlow(100)
    var calciumHardness = MutableStateFlow(250)
    var cyanuricAcid = MutableStateFlow(40)
    var saltPpm = MutableStateFlow(3000)
    var waterClarity = MutableStateFlow("Crystal Clear")
    var filterPsi = MutableStateFlow(14)
    var filterBackwashed = MutableStateFlow(false)
    var techNotes = MutableStateFlow("")

    // Chemicals added
    var liquidChlorineOz = MutableStateFlow(0.0)
    var muriaticAcidOz = MutableStateFlow(0.0)
    var trichlorTabs = MutableStateFlow(0)
    var shockLbs = MutableStateFlow(0.0)
    var bakingSodaLbs = MutableStateFlow(0.0)
    var saltLbs = MutableStateFlow(0.0)

    // Checklist
    var skimmersChecked = MutableStateFlow(true)
    var pumpBasketChecked = MutableStateFlow(true)
    var surfaceSkimmed = MutableStateFlow(true)
    var wallsBrushed = MutableStateFlow(true)
    var vacuumChecked = MutableStateFlow(true)
    var equipmentInspected = MutableStateFlow(true)
    var gateLocked = MutableStateFlow(true)

    // Dynamic Dosage Plan derived from current test readings
    val currentDosagePlan: StateFlow<ChemicalDosagePlan> = combine(
        _activeReportCustomer,
        freeChlorine,
        phLevel,
        alkalinity,
        saltPpm
    ) { customer, fc, ph, alk, salt ->
        val gallons = customer?.poolGallons ?: 15000
        val isSalt = customer?.poolType?.contains("Salt", ignoreCase = true) == true
        ChemicalCalculator.calculateDosage(gallons, fc, ph, alk, salt, isSalt)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ChemicalCalculator.calculateDosage(15000, 3.0, 7.4, 100, 3000, false)
    )

    // UI Events
    private val _uiEvents = MutableSharedFlow<UiMessage>()
    val uiEvents: SharedFlow<UiMessage> = _uiEvents.asSharedFlow()

    init {
        // Collect customers for selected day to update route
        viewModelScope.launch {
            combine(allCustomers, _selectedDay) { customers, day ->
                customers.filter { it.serviceDayOfWeek.equals(day, ignoreCase = true) && it.isActive }
                    .sortedBy { it.stopOrder }
            }.collect { dayCustomers ->
                if (_optimizedRouteResult.value == null) {
                    val initialRes = RouteOptimizer.optimizeRoute(currentTechLat, currentTechLon, dayCustomers)
                    _optimizedRouteResult.value = initialRes
                }
            }
        }

        // Initialize biometric lock if enabled in settings
        viewModelScope.launch {
            stripeConfig.collect { config ->
                if (config != null && config.biometricLockEnabled) {
                    // Lock app on launch
                    _isAppLocked.value = true
                }
            }
        }
    }

    fun optimizeRouteNow() {
        viewModelScope.launch {
            _isOptimizing.value = true
            val currentCustomers = allCustomers.value
                .filter { it.serviceDayOfWeek.equals(_selectedDay.value, ignoreCase = true) && it.isActive }

            val result = RouteOptimizer.optimizeRoute(currentTechLat, currentTechLon, currentCustomers)
            _optimizedRouteResult.value = result
            _isOptimizing.value = false

            // Update stop orders in database
            result.orderedCustomers.forEachIndexed { index, customer ->
                repository.saveCustomer(customer.copy(stopOrder = index + 1))
            }

            _uiEvents.emit(
                UiMessage("Route Optimized! Saved ${result.savingsDistanceMiles} mi (${result.savingsMinutes} mins drive time)")
            )
        }
    }

    fun startServiceForCustomer(customer: Customer) {
        _activeReportCustomer.value = customer
        // Reset or initialize values based on pool
        freeChlorine.value = 3.0
        totalChlorine.value = 3.0
        phLevel.value = 7.4
        alkalinity.value = 100
        saltPpm.value = if (customer.poolType.contains("Salt", ignoreCase = true)) 3100 else 0
        techNotes.value = ""
        liquidChlorineOz.value = 0.0
        muriaticAcidOz.value = 0.0
        trichlorTabs.value = 0
        shockLbs.value = 0.0
        bakingSodaLbs.value = 0.0
        saltLbs.value = 0.0
        filterPsi.value = 14
        filterBackwashed.value = false

        _currentDestination.value = NavigationDestination.SERVICE
    }

    fun saveServiceReport(onComplete: (ServiceReport) -> Unit) {
        val customer = _activeReportCustomer.value ?: return
        viewModelScope.launch {
            val report = ServiceReport(
                id = "rep_${UUID.randomUUID()}",
                customerId = customer.id,
                customerName = customer.name,
                address = customer.address,
                serviceTimestamp = System.currentTimeMillis(),
                technicianName = "Rainbow Pools Lead Tech",
                freeChlorine = freeChlorine.value,
                totalChlorine = totalChlorine.value,
                pH = phLevel.value,
                totalAlkalinity = alkalinity.value,
                calciumHardness = calciumHardness.value,
                cyanuricAcid = cyanuricAcid.value,
                saltPpm = saltPpm.value,
                waterClarity = waterClarity.value,
                liquidChlorineOz = liquidChlorineOz.value,
                muriaticAcidOz = muriaticAcidOz.value,
                trichlorTabsCount = trichlorTabs.value,
                shockLbs = shockLbs.value,
                bakingSodaLbs = bakingSodaLbs.value,
                saltLbs = saltLbs.value,
                skimmerBasketsEmptied = skimmersChecked.value,
                pumpBasketEmptied = pumpBasketChecked.value,
                surfaceSkimmed = surfaceSkimmed.value,
                wallsBrushed = wallsBrushed.value,
                vacuumedOrRoboticChecked = vacuumChecked.value,
                filterBackwashed = filterBackwashed.value,
                filterPressurePsi = filterPsi.value,
                equipmentInspected = equipmentInspected.value,
                gateLockedOnDeparture = gateLocked.value,
                technicianNotes = techNotes.value
            )

            repository.submitServiceReport(report)

            // Auto-invoice if configured
            val config = stripeConfig.value
            if (config != null && config.autoInvoicingEnabled) {
                repository.createInvoice(
                    customerId = customer.id,
                    customerName = customer.name,
                    customerEmail = customer.email,
                    amount = customer.monthlyRate,
                    description = "Regular Pool Maintenance & Chemical Service"
                )
            }

            _uiEvents.emit(UiMessage("Service Report recorded for ${customer.name}"))
            onComplete(report)
        }
    }

    fun createNewCustomer(
        name: String,
        phone: String,
        email: String,
        address: String,
        gallons: Int,
        poolType: String,
        surfaceType: String,
        rate: Double,
        day: String,
        gateCode: String,
        petWarning: String,
        notes: String = "",
        lat: Double = 33.4500 + (Math.random() - 0.5) * 0.1,
        lon: Double = -112.0700 + (Math.random() - 0.5) * 0.1
    ) {
        viewModelScope.launch {
            val customer = Customer(
                id = "cust_${UUID.randomUUID().toString().take(8)}",
                name = name,
                phone = phone,
                email = email,
                address = address,
                latitude = lat,
                longitude = lon,
                gateCode = gateCode,
                petWarning = petWarning,
                poolGallons = gallons,
                poolType = poolType,
                surfaceType = surfaceType,
                equipmentNotes = "Hayward VS pump, Cartridge filter",
                notes = notes,
                monthlyRate = rate,
                serviceDayOfWeek = day,
                stopOrder = allCustomers.value.count { it.serviceDayOfWeek.equals(day, ignoreCase = true) } + 1
            )
            repository.saveCustomer(customer)
            _uiEvents.emit(UiMessage("Customer $name added to $day route"))
        }
    }

    fun updateCustomer(customer: Customer) {
        viewModelScope.launch {
            repository.saveCustomer(customer)
            _uiEvents.emit(UiMessage("Customer ${customer.name} updated successfully"))
        }
    }

    fun deleteCustomer(customer: Customer) {
        viewModelScope.launch {
            repository.deleteCustomer(customer)
            if (_activePortalCustomer.value?.id == customer.id) {
                _activePortalCustomer.value = null
            }
            if (_selectedCustomer.value?.id == customer.id) {
                _selectedCustomer.value = null
            }
            _uiEvents.emit(UiMessage("Account for ${customer.name} deleted"))
        }
    }

    fun submitPortalServiceRequest(customerId: String, requestText: String) {
        viewModelScope.launch {
            val cust = allCustomers.value.find { it.id == customerId } ?: return@launch
            val updatedNotes = if (cust.notes.isBlank()) {
                "Customer Portal Request: $requestText"
            } else {
                "${cust.notes}\n[Portal Request: $requestText]"
            }
            repository.saveCustomer(cust.copy(notes = updatedNotes))
            notificationHelper.sendScheduleChangeAlert(
                "Customer Request: ${cust.name}",
                requestText
            )
            _uiEvents.emit(UiMessage("Service request submitted to Rainbow Pools team!"))
        }
    }

    fun createInvoice(
        customerId: String,
        customerName: String,
        customerEmail: String,
        amount: Double,
        description: String
    ) {
        viewModelScope.launch {
            repository.createInvoice(
                customerId = customerId,
                customerName = customerName,
                customerEmail = customerEmail,
                amount = amount,
                description = description
            )
            _uiEvents.emit(UiMessage("Stripe Invoice created for $customerName ($$amount)"))
        }
    }

    fun markInvoicePaid(invoiceId: String, method: String) {
        viewModelScope.launch {
            repository.markInvoicePaid(invoiceId, method)
            _uiEvents.emit(UiMessage("Payment recorded ($method)"))
        }
    }

    fun updateStripeSettings(
        accountId: String,
        pubKey: String,
        secretKey: String,
        isLive: Boolean,
        autoInvoice: Boolean,
        biometricLock: Boolean
    ) {
        viewModelScope.launch {
            val current = stripeConfig.value ?: StripeConfig()
            val updated = current.copy(
                stripeAccountId = accountId,
                publishableKey = pubKey,
                secretKey = secretKey,
                isLiveMode = isLive,
                autoInvoicingEnabled = autoInvoice,
                biometricLockEnabled = biometricLock,
                isConnected = accountId.isNotBlank()
            )
            repository.saveStripeConfig(updated)
            _uiEvents.emit(UiMessage("Stripe Account & Security settings updated"))
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            repository.syncPendingDataNow()
            _uiEvents.emit(UiMessage("Cloud synchronization complete!"))
        }
    }

    fun resetSampleData() {
        viewModelScope.launch {
            repository.resetToSampleData()
            _uiEvents.emit(UiMessage("Sample customer route accounts reloaded"))
        }
    }

    fun sendTestAppointmentReminder(customer: Customer) {
        notificationHelper.sendAppointmentReminder(customer.name, customer.address)
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Notification sent: Next Stop ${customer.name}"))
        }
    }

    fun sendScheduleChangeNotification(day: String) {
        notificationHelper.sendScheduleChangeAlert(
            "Schedule Update: $day Route",
            "Route order optimized for lowest travel time. Weather is clear."
        )
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Route schedule notification dispatched"))
        }
    }

    fun unlockAppWithPin(pin: String): Boolean {
        val expected = stripeConfig.value?.masterPin ?: "1234"
        return if (pin == expected) {
            _isAppLocked.value = false
            true
        } else {
            false
        }
    }

    fun unlockAppBiometricSuccess() {
        _isAppLocked.value = false
    }
}
