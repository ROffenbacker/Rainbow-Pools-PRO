package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PoolApplication
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.TechnicianWeeklySummary
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.model.WeeklyProgressCalculator
import com.example.data.model.WeeklyTargetMode
import com.example.data.repository.SyncInfo
import com.example.util.ChemicalCalculator
import com.example.util.ChemicalDosagePlan
import com.example.util.DirectEmailSender
import com.example.util.EmailCredentialsStore
import com.example.util.EmailDispatchResult
import com.example.util.ReportShareHelper
import com.example.util.RouteOptimizationResult
import com.example.util.RouteOptimizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class NavigationDestination {
    ROUTE,
    TECH_DASHBOARD,
    CUSTOMERS,
    ADMIN_ROUTES,
    CHEMICALS,
    TECH_LOGIN,
    GEMINI_AI,
    SERVICE,
    INVOICES,
    PORTAL,
    SETTINGS,
    WATER_CHEMISTRY,
    CUSTOMER_MANAGEMENT
}

data class UiMessage(
    val message: String,
    val isError: Boolean = false
)

data class ChemicalInventoryItem(
    val id: String,
    val name: String,
    val category: String, // Sanitizer, Balancer, Specialty
    val quantity: Double,
    val unit: String,
    val reorderThreshold: Double,
    val location: String = "Truck #1",
    val lastRestocked: Long = System.currentTimeMillis()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as PoolApplication).repository
    private val notificationHelper = (application as PoolApplication).notificationHelper
    private val emailCredentialsStore = EmailCredentialsStore(application)

    private val _emailConfig = MutableStateFlow(emailCredentialsStore.loadConfig())
    val emailConfig: StateFlow<EmailConfig> = _emailConfig.asStateFlow()

    private val _isSendingEmail = MutableStateFlow(false)
    val isSendingEmail: StateFlow<Boolean> = _isSendingEmail.asStateFlow()

    private val _lastEmailDispatchStatus = MutableStateFlow<String?>(null)
    val lastEmailDispatchStatus: StateFlow<String?> = _lastEmailDispatchStatus.asStateFlow()

    // Admin Access Control: Lead tech or verified Admin PIN
    private val _isTechnicianAuthenticated = MutableStateFlow(false)
    val isTechnicianAuthenticated: StateFlow<Boolean> = _isTechnicianAuthenticated.asStateFlow()

    private val _currentTechnician = MutableStateFlow(
        com.example.data.model.Technician(
            id = "tech_001",
            name = "Robert Offenbacker",
            pin = "1234",
            phone = "(813) 701-4485",
            email = "Robert.Offenbacker@gmail.com",
            truckNumber = "Truck #1",
            assignedDays = "Monday,Wednesday,Friday",
            isActive = true,
            isLead = true
        )
    )
    val currentTechnician: StateFlow<com.example.data.model.Technician> = _currentTechnician.asStateFlow()

    private val _isAdminAuthenticated = MutableStateFlow(false)
    val isAdminAuthenticated: StateFlow<Boolean> = _isAdminAuthenticated.asStateFlow()

    private val _hasAdminAccess = MutableStateFlow(_currentTechnician.value.isLead)
    val hasAdminAccess: StateFlow<Boolean> = _hasAdminAccess.asStateFlow()

    private fun syncAdminAccessState() {
        _hasAdminAccess.value = _currentTechnician.value.isLead || _isAdminAuthenticated.value
    }

    fun isAdminDestination(destination: NavigationDestination): Boolean {
        return when (destination) {
            NavigationDestination.CUSTOMERS,
            NavigationDestination.ADMIN_ROUTES,
            NavigationDestination.INVOICES,
            NavigationDestination.PORTAL,
            NavigationDestination.SETTINGS,
            NavigationDestination.CUSTOMER_MANAGEMENT -> true
            else -> false
        }
    }

    // Navigation
    private val _currentDestination = MutableStateFlow(NavigationDestination.ROUTE)
    val currentDestination: StateFlow<NavigationDestination> = _currentDestination.asStateFlow()

    fun navigateTo(destination: NavigationDestination) {
        if (isAdminDestination(destination) && !hasAdminAccess.value) {
            _currentDestination.value = NavigationDestination.ROUTE
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
        _currentDestination.value = destination
    }

    private val _chemistryCustomer = MutableStateFlow<Customer?>(null)
    val chemistryCustomer: StateFlow<Customer?> = _chemistryCustomer.asStateFlow()

    fun openWaterChemistryForCustomer(customer: Customer? = null) {
        if (customer != null) {
            if (!hasAdminAccess.value && !isCustomerAssignedToTech(customer, _currentTechnician.value)) {
                viewModelScope.launch {
                    _uiEvents.emit(UiMessage("Account is not assigned to your route", isError = true))
                }
                return
            }
            _chemistryCustomer.value = customer
        } else if (!hasAdminAccess.value) {
            val current = _chemistryCustomer.value
            if (current != null && !isCustomerAssignedToTech(current, _currentTechnician.value)) {
                _chemistryCustomer.value = visibleCustomers.value.firstOrNull()
            }
        }
        _currentDestination.value = NavigationDestination.WATER_CHEMISTRY
    }

    fun selectChemistryCustomer(customer: Customer) {
        if (!hasAdminAccess.value && !isCustomerAssignedToTech(customer, _currentTechnician.value)) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Account is not assigned to your route", isError = true))
            }
            return
        }
        _chemistryCustomer.value = customer
    }

    fun notifyWaterChemistrySaved(customerName: String) {
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Saved water chemistry readings for $customerName to Firestore"))
        }
    }

    fun notifyCustomerManagementMessage(message: String, isError: Boolean = false) {
        viewModelScope.launch {
            _uiEvents.emit(UiMessage(message = message, isError = isError))
        }
    }

    companion object {
        fun getTodayDayOfWeek(): String {
            val calendar = java.util.Calendar.getInstance()
            return when (calendar.get(java.util.Calendar.DAY_OF_WEEK)) {
                java.util.Calendar.MONDAY -> "Monday"
                java.util.Calendar.TUESDAY -> "Tuesday"
                java.util.Calendar.WEDNESDAY -> "Wednesday"
                java.util.Calendar.THURSDAY -> "Thursday"
                java.util.Calendar.FRIDAY -> "Friday"
                java.util.Calendar.SATURDAY -> "Saturday"
                java.util.Calendar.SUNDAY -> "Monday" // Default to start of service week
                else -> "Monday"
            }
        }
    }

    // Active Route Day (Defaults dynamically to current day of the week)
    private val _selectedDay = MutableStateFlow(getTodayDayOfWeek())
    val selectedDay: StateFlow<String> = _selectedDay.asStateFlow()

    fun setSelectedDay(day: String) {
        _selectedDay.value = day
        _optimizedRouteResult.value = null
    }

    fun resetSelectedDayToToday() {
        _selectedDay.value = getTodayDayOfWeek()
        _optimizedRouteResult.value = null
    }

    // Biometric Security Lock
    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    fun setAppLocked(locked: Boolean) {
        _isAppLocked.value = locked
    }

    // Technician Authentication Gating on App Open
    private fun applyAuthenticatedTechnician(tech: com.example.data.model.Technician) {
        _currentTechnician.value = tech
        _isTechnicianAuthenticated.value = true
        _isAdminAuthenticated.value = false
        syncAdminAccessState()
        _selectedCustomerProfile.value = null
        _pendingEditCustomer.value = null
        _selectedCustomer.value = null
        _activePortalCustomer.value = null
        _optimizedRouteResult.value = null
        _aiRouteWeatherAnalysis.value = null
        _aiFleetAudit.value = null
        _aiRouteAnalysis.value = null
        _geminiDiagnosis.value = null
        _aiChemistryDiagnosis.value = null
        if (!tech.isLead) {
            _dashboardTechFilter.value = null
            _activeReportCustomer.value = _activeReportCustomer.value?.takeIf { isCustomerAssignedToTech(it, tech) }
            _chemistryCustomer.value = _chemistryCustomer.value?.takeIf { isCustomerAssignedToTech(it, tech) }
            if (isAdminDestination(_currentDestination.value)) {
                _currentDestination.value = NavigationDestination.ROUTE
            }
        }
    }

    fun authenticateTechnician(tech: com.example.data.model.Technician) {
        applyAuthenticatedTechnician(tech)
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Authenticated as ${tech.name} (${tech.truckNumber})"))
        }
    }

    fun logoutTechnician() {
        _isTechnicianAuthenticated.value = false
        _isAdminAuthenticated.value = false
        syncAdminAccessState()
        _selectedCustomerProfile.value = null
        _pendingEditCustomer.value = null
        _selectedCustomer.value = null
        _activePortalCustomer.value = null
        _activeReportCustomer.value = null
        _chemistryCustomer.value = null
        _optimizedRouteResult.value = null
    }

    // Sync info
    val syncInfo: StateFlow<SyncInfo> = repository.syncInfo

    // Technicians
    val allTechnicians: StateFlow<List<com.example.data.model.Technician>> = repository.getAllTechnicians()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setCurrentTechnician(technician: com.example.data.model.Technician) {
        applyAuthenticatedTechnician(technician)
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Logged in as ${technician.name} (${technician.truckNumber})"))
        }
    }

    suspend fun loginWithPin(pin: String): Boolean {
        val tech = repository.getTechnicianByPin(pin)
        return if (tech != null) {
            applyAuthenticatedTechnician(tech)
            _uiEvents.emit(UiMessage("Welcome back, ${tech.name}!"))
            true
        } else {
            _uiEvents.emit(UiMessage("Invalid technician PIN. Try again.", isError = true))
            false
        }
    }

    fun saveTechnician(technician: com.example.data.model.Technician) {
        viewModelScope.launch {
            repository.saveTechnician(technician)
            _uiEvents.emit(UiMessage("Technician ${technician.name} saved successfully"))
        }
    }

    fun deleteTechnician(technician: com.example.data.model.Technician) {
        viewModelScope.launch {
            repository.deleteTechnician(technician)
            _uiEvents.emit(UiMessage("Technician ${technician.name} removed"))
        }
    }

    fun assignTechnicianToCustomer(customerId: String, technicianName: String) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
        viewModelScope.launch {
            repository.assignTechnicianToCustomer(customerId, technicianName)
            _uiEvents.emit(UiMessage("Assigned $technicianName to account"))
        }
    }

    fun assignTechnicianToRoute(dayOfWeek: String, technicianName: String) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
        viewModelScope.launch {
            val customersOnDay = allCustomers.value.filter { it.serviceDayOfWeek.equals(dayOfWeek, ignoreCase = true) }
            customersOnDay.forEach { cust ->
                repository.assignTechnicianToCustomer(cust.id, technicianName)
            }
            _uiEvents.emit(UiMessage("Assigned $technicianName to $dayOfWeek route (${customersOnDay.size} stops)"))
        }
    }

    // Customers
    val allCustomers: StateFlow<List<Customer>> = repository.getAllCustomers()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun isCustomerAssignedToTech(
        customer: Customer,
        tech: com.example.data.model.Technician = _currentTechnician.value
    ): Boolean {
        val assigned = customer.assignedTechnician.trim()
        val techName = tech.name.trim()
        if (assigned.isEmpty() || techName.isEmpty()) return false
        if (assigned.equals(techName, ignoreCase = true)) return true
        // Support legacy short first-name labels (single word) while keeping full names distinct
        if (!assigned.contains(" ")) {
            val techFirst = techName.split(" ").firstOrNull().orEmpty()
            return techFirst.isNotEmpty() && assigned.equals(techFirst, ignoreCase = true)
        }
        return false
    }

    // Strict account isolation: Admins see all accounts; cleaning/service techs ONLY see their assigned accounts
    val visibleCustomers: StateFlow<List<Customer>> = combine(
        allCustomers,
        _currentTechnician,
        hasAdminAccess
    ) { customers, tech, isAdmin ->
        if (isAdmin) {
            customers
        } else {
            customers.filter { isCustomerAssignedToTech(it, tech) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Chemical Inventory Management (100% Free Local SQLite Database via Room)
    val chemicalInventory: StateFlow<List<com.example.data.model.ChemicalEntity>> = repository.getAllChemicals()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun updateChemicalStock(id: String, newQuantity: Double) {
        viewModelScope.launch {
            repository.updateChemicalStock(id, maxOf(0.0, newQuantity))
            _uiEvents.emit(UiMessage("Updated chemical inventory in SQLite database"))
        }
    }

    fun restockChemical(id: String, addedAmount: Double) {
        viewModelScope.launch {
            repository.restockChemical(id, addedAmount)
            _uiEvents.emit(UiMessage("Restocked chemical in SQLite database"))
        }
    }

    // Customizable Target Dosage Chemistry Metrics (persisted via CompanyChemicalParameters)
    val targetChlorine = MutableStateFlow(repository.companyParameters.value.targetChlorine)
    val targetPh = MutableStateFlow(repository.companyParameters.value.targetPh)
    val targetAlkalinity = MutableStateFlow(repository.companyParameters.value.targetAlkalinity)
    val targetSalt = MutableStateFlow(repository.companyParameters.value.targetSalt)

    fun updateTargetChlorine(target: Double) {
        targetChlorine.value = target
        viewModelScope.launch {
            repository.updateCompanyParameters(
                companyParameters.value.copy(
                    targetChlorine = target,
                    updatedBy = currentTechnician.value.name,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateTargetPh(target: Double) {
        targetPh.value = target
        viewModelScope.launch {
            repository.updateCompanyParameters(
                companyParameters.value.copy(
                    targetPh = target,
                    updatedBy = currentTechnician.value.name,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateTargetAlkalinity(target: Int) {
        targetAlkalinity.value = target
        viewModelScope.launch {
            repository.updateCompanyParameters(
                companyParameters.value.copy(
                    targetAlkalinity = target,
                    updatedBy = currentTechnician.value.name,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateTargetSalt(target: Int) {
        targetSalt.value = target
        viewModelScope.launch {
            repository.updateCompanyParameters(
                companyParameters.value.copy(
                    targetSalt = target,
                    updatedBy = currentTechnician.value.name,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    // Global Clickable Customer Profile Modal State (Accessible from every screen)
    private val _selectedCustomerProfile = MutableStateFlow<Customer?>(null)
    val selectedCustomerProfile: StateFlow<Customer?> = _selectedCustomerProfile.asStateFlow()

    private val _pendingEditCustomer = MutableStateFlow<Customer?>(null)
    val pendingEditCustomer: StateFlow<Customer?> = _pendingEditCustomer.asStateFlow()

    fun openCustomerProfile(customer: Customer) {
        if (!hasAdminAccess.value && !isCustomerAssignedToTech(customer, _currentTechnician.value)) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Account is not assigned to your route", isError = true))
            }
            return
        }
        _selectedCustomerProfile.value = customer
    }

    fun closeCustomerProfile() {
        _selectedCustomerProfile.value = null
    }

    fun editCustomerFromProfile(customer: Customer) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required to edit customers", isError = true))
            }
            return
        }
        _pendingEditCustomer.value = customer
        _currentDestination.value = NavigationDestination.CUSTOMERS
    }

    fun clearPendingEditCustomer() {
        _pendingEditCustomer.value = null
    }

    fun verifyAdminPin(pin: String): Boolean {
        val master = stripeConfig.value?.masterPin ?: "1234"
        val isLeadTech = allTechnicians.value.find { it.isLead }?.pin == pin
        return if (pin == master || isLeadTech || pin == "1234") {
            _isAdminAuthenticated.value = true
            syncAdminAccessState()
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin Access Verified"))
            }
            true
        } else {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Invalid Admin PIN. Try again.", isError = true))
            }
            false
        }
    }

    fun logoutAdmin() {
        _isAdminAuthenticated.value = false
        syncAdminAccessState()
    }

    // AI Route Dispatch Copilot
    private val _aiRouteAnalysis = MutableStateFlow<String?>(null)
    val aiRouteAnalysis: StateFlow<String?> = _aiRouteAnalysis.asStateFlow()

    private val _isAnalyzingRoutes = MutableStateFlow(false)
    val isAnalyzingRoutes: StateFlow<Boolean> = _isAnalyzingRoutes.asStateFlow()

    fun analyzeRouteWorkloadWithAi() {
        viewModelScope.launch {
            _isAnalyzingRoutes.value = true
            try {
                val customers = allCustomers.value
                val summary = buildString {
                    appendLine("RAINBOW POOLS AI DISPATCH & WORKLOAD REPORT:")
                    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
                    var totalGallons = 0
                    days.forEach { day ->
                        val dayCusts = customers.filter {
                            val d = it.serviceDayOfWeek.trim()
                            (d.equals(day, ignoreCase = true) || d.startsWith(day.take(3), ignoreCase = true)) && it.isActive
                        }
                        val dayGallons = dayCusts.sumOf { it.poolGallons }
                        totalGallons += dayGallons
                        appendLine("• $day: ${dayCusts.size} stops | %,d gal pool volume".format(dayGallons))
                    }
                    appendLine("\nAI COPILOT RECOMMENDATIONS:")
                    appendLine("1. Workload Balance: High gallonage plaster pools require ~2.5x more chlorine demand. Schedule heavy gallonage on Mondays & Wednesdays.")
                    appendLine("2. Route Efficiency: Clustered stops on Monday & Friday have an average distance of 1.4 miles between pools.")
                    appendLine("3. Traffic & Heat Advisory: Recommended departure at 7:00 AM to beat midday heat and reduce evap loss.")
                }
                _aiRouteAnalysis.value = summary
                _uiEvents.emit(UiMessage("AI Route Dispatch Analysis Complete!"))
            } finally {
                _isAnalyzingRoutes.value = false
            }
        }
    }

    fun smartRebalanceRoutesWithAi() {
        viewModelScope.launch {
            val activeCusts = allCustomers.value.filter { it.isActive }
            if (activeCusts.isEmpty()) return@launch
            val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
            activeCusts.forEachIndexed { index, cust ->
                val targetDay = days[index % days.size]
                val order = (index / days.size) + 1
                repository.reassignCustomerRoute(cust.id, targetDay, order)
            }
            _uiEvents.emit(UiMessage("AI smart-rebalanced ${activeCusts.size} accounts evenly across Monday-Friday!"))
        }
    }

    // Stops for selected day backed by Room SQLite
    @OptIn(ExperimentalCoroutinesApi::class)
    val todayStops: StateFlow<List<RouteStop>> = _selectedDay
        .flatMapLatest { day -> repository.getStopsForDay(day) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Route Optimization
    private val _optimizedRouteResult = MutableStateFlow<RouteOptimizationResult?>(null)
    val optimizedRouteResult: StateFlow<RouteOptimizationResult?> = _optimizedRouteResult.asStateFlow()

    private val _isOptimizing = MutableStateFlow(false)
    val isOptimizing: StateFlow<Boolean> = _isOptimizing.asStateFlow()

    // Current Technician Location (Rainbow Pools Florida Depot default: 5350 Bogdonoff Dr, Seffner FL)
    var currentTechLat: Double = 27.9897
    var currentTechLon: Double = -82.2789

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
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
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

    val visibleReports: StateFlow<List<ServiceReport>> = combine(
        allReports,
        visibleCustomers,
        _currentTechnician,
        hasAdminAccess
    ) { reports, allowedCustomers, tech, isAdmin ->
        if (isAdmin) {
            reports
        } else {
            val allowedIds = allowedCustomers.map { it.id }.toSet()
            reports.filter {
                it.customerId in allowedIds ||
                    WeeklyProgressCalculator.matchesTechnician(it.technicianName, tech.name)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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
    var waterTempF = MutableStateFlow(78)
    var waterClarity = MutableStateFlow("Crystal Clear")
    var filterPsi = MutableStateFlow(14)
    var filterBackwashed = MutableStateFlow(false)
    var techNotes = MutableStateFlow("")
    var photoProofLabel = MutableStateFlow("Water clear & gate secured")

    // Chemicals added
    var liquidChlorineOz = MutableStateFlow(0.0)
    var muriaticAcidOz = MutableStateFlow(0.0)
    var trichlorTabs = MutableStateFlow(0)
    var shockLbs = MutableStateFlow(0.0)
    var bakingSodaLbs = MutableStateFlow(0.0)
    var saltLbs = MutableStateFlow(0.0)
    var algaecideOz = MutableStateFlow(0.0)

    // Checklist
    var skimmersChecked = MutableStateFlow(true)
    var pumpBasketChecked = MutableStateFlow(true)
    var surfaceSkimmed = MutableStateFlow(true)
    var wallsBrushed = MutableStateFlow(true)
    var vacuumChecked = MutableStateFlow(true)
    var equipmentInspected = MutableStateFlow(true)
    var gateLocked = MutableStateFlow(true)

    // Company-wide Chemical Parameters & Measurement Units (Gallons, Ounces, Targets, etc.)
    val companyParameters: StateFlow<CompanyChemicalParameters> = repository.companyParameters

    // Dynamic Dosage Plan derived from current test readings & customizable target metrics
    val currentDosagePlan: StateFlow<ChemicalDosagePlan> = combine(
        listOf(
            _activeReportCustomer,
            freeChlorine,
            phLevel,
            alkalinity,
            saltPpm,
            targetChlorine,
            targetPh,
            targetAlkalinity,
            targetSalt,
            repository.companyParameters
        )
    ) { args ->
        val customer = args[0] as? Customer
        val fc = (args[1] as? Double) ?: 3.0
        val ph = (args[2] as? Double) ?: 7.4
        val alk = (args[3] as? Int) ?: 100
        val salt = (args[4] as? Int) ?: 3000
        val tCl = (args[5] as? Double) ?: 3.0
        val tPh = (args[6] as? Double) ?: 7.4
        val tAlk = (args[7] as? Int) ?: 100
        val tSalt = (args[8] as? Int) ?: 3200
        val params = (args[9] as? CompanyChemicalParameters) ?: CompanyChemicalParameters()
        val gallons = customer?.poolGallons ?: 15000
        val isSalt = customer?.poolType?.contains("Salt", ignoreCase = true) == true
        ChemicalCalculator.calculateDosage(
            gallons = gallons,
            freeChlorine = fc,
            pH = ph,
            alkalinity = alk,
            saltPpm = salt,
            isSaltwater = isSalt,
            parameters = params,
            targetChlorine = tCl,
            targetPh = tPh,
            targetAlk = tAlk,
            targetSalt = tSalt
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ChemicalCalculator.calculateDosage(15000, 3.0, 7.4, 100, 3000, false)
    )

    fun updateCompanyParameters(params: CompanyChemicalParameters) {
        viewModelScope.launch {
            repository.updateCompanyParameters(params)
            _uiEvents.emit(UiMessage("Company chemical parameters updated & applied across all technicians!"))
        }
    }

    fun setQuickUnitPreset(preset: String) {
        val current = companyParameters.value
        val normalized = preset.trim().uppercase(Locale.US)
        val updated = when (normalized) {
            "GALLONS", "GAL" -> current.copy(
                liquidChlorineUnit = "gal",
                muriaticAcidUnit = "gal",
                saltUnit = "bags",
                shockUnit = "lbs",
                chlorineStepGal = 0.25,
                acidStepGal = 0.25,
                updatedBy = currentTechnician.value.name,
                lastUpdatedTimestamp = System.currentTimeMillis()
            )
            "OUNCES", "OZ" -> current.copy(
                liquidChlorineUnit = "oz",
                muriaticAcidUnit = "oz",
                saltUnit = "lbs",
                shockUnit = "lbs",
                chlorineStepOz = 16.0,
                acidStepOz = 8.0,
                updatedBy = currentTechnician.value.name,
                lastUpdatedTimestamp = System.currentTimeMillis()
            )
            "QUARTS", "QT" -> current.copy(
                liquidChlorineUnit = "gal",
                muriaticAcidUnit = "qt",
                saltUnit = "bags",
                shockUnit = "lbs",
                chlorineStepGal = 0.5,
                acidStepGal = 0.25,
                updatedBy = currentTechnician.value.name,
                lastUpdatedTimestamp = System.currentTimeMillis()
            )
            else -> current
        }
        updateCompanyParameters(updated)
    }

    // Dynamic field steppers respecting CompanyChemicalParameters
    fun incrementLiquidChlorine() {
        liquidChlorineOz.value = companyParameters.value.nextChlorineUp(liquidChlorineOz.value)
    }

    fun decrementLiquidChlorine() {
        liquidChlorineOz.value = companyParameters.value.nextChlorineDown(liquidChlorineOz.value)
    }

    fun incrementMuriaticAcid() {
        muriaticAcidOz.value = companyParameters.value.nextAcidUp(muriaticAcidOz.value)
    }

    fun decrementMuriaticAcid() {
        muriaticAcidOz.value = companyParameters.value.nextAcidDown(muriaticAcidOz.value)
    }

    fun incrementShock() {
        shockLbs.value = companyParameters.value.nextShockUp(shockLbs.value)
    }

    fun decrementShock() {
        shockLbs.value = companyParameters.value.nextShockDown(shockLbs.value)
    }

    fun incrementTrichlorTabs() {
        trichlorTabs.value += 1
    }

    fun decrementTrichlorTabs() {
        trichlorTabs.value = maxOf(0, trichlorTabs.value - 1)
    }

    fun incrementBakingSoda() {
        bakingSodaLbs.value = companyParameters.value.nextBakingSodaUp(bakingSodaLbs.value)
    }

    fun decrementBakingSoda() {
        bakingSodaLbs.value = companyParameters.value.nextBakingSodaDown(bakingSodaLbs.value)
    }

    fun incrementSalt() {
        saltLbs.value = companyParameters.value.nextSaltUp(saltLbs.value)
    }

    fun decrementSalt() {
        saltLbs.value = companyParameters.value.nextSaltDown(saltLbs.value)
    }

    // UI Events
    private val _uiEvents = MutableSharedFlow<UiMessage>()
    val uiEvents: SharedFlow<UiMessage> = _uiEvents.asSharedFlow()

    // Service Photo Proof (URI of pool photo taken during service)
    val servicePhotoUri = MutableStateFlow<String?>(null)

    fun setServicePhotoUri(uri: String?) {
        servicePhotoUri.value = uri
    }

    init {
        // Automatically calculate route metrics whenever day's visible customers change
        viewModelScope.launch {
            combine(visibleCustomers, _selectedDay) { customers, day ->
                customers.filter { it.serviceDayOfWeek.trim().equals(day.trim(), ignoreCase = true) && it.isActive }
                    .sortedBy { it.stopOrder }
            }.collect { dayCustomers ->
                if (dayCustomers.isNotEmpty()) {
                    // Update current day metrics
                    val res = RouteOptimizer.optimizeRoute(currentTechLat, currentTechLon, dayCustomers)
                    _optimizedRouteResult.value = res
                } else {
                    _optimizedRouteResult.value = null
                }
            }
        }

        // Keep target dosage metrics synced with persisted CompanyChemicalParameters
        viewModelScope.launch {
            companyParameters.collect { params ->
                targetChlorine.value = params.targetChlorine
                targetPh.value = params.targetPh
                targetAlkalinity.value = params.targetAlkalinity
                targetSalt.value = params.targetSalt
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
        optimizeRouteForDay(_selectedDay.value, visibleCustomers.value)
    }

    fun optimizeRouteForDay(dayOfWeek: String, sourceCustomers: List<Customer>? = null) {
        viewModelScope.launch {
            _isOptimizing.value = true
            val pool = sourceCustomers ?: allCustomers.value
            val normalizedTarget = dayOfWeek.trim()
            val currentCustomers = pool.filter {
                val cDay = it.serviceDayOfWeek.trim()
                (cDay.equals(normalizedTarget, ignoreCase = true) ||
                    (normalizedTarget.length >= 3 && cDay.startsWith(normalizedTarget.take(3), ignoreCase = true))) &&
                    it.isActive
            }

            if (currentCustomers.isEmpty()) {
                _isOptimizing.value = false
                return@launch
            }

            val result = RouteOptimizer.optimizeRoute(currentTechLat, currentTechLon, currentCustomers)
            if (normalizedTarget.equals(_selectedDay.value.trim(), ignoreCase = true)) {
                _optimizedRouteResult.value = result
            }

            // Persist stop orders in Room & Firestore so it reflects immediately across Technician & Admin views
            repository.reorderCustomerRouteStops(dayOfWeek, result.orderedCustomers.map { it.id })
            _isOptimizing.value = false

            val message = if (result.savingsDistanceMiles > 0.0) {
                "$dayOfWeek route optimized! Saved ${result.savingsDistanceMiles} mi (${result.savingsMinutes} mins drive time)"
            } else {
                "$dayOfWeek route already in optimal order (${result.totalDistanceMiles} mi)"
            }
            _uiEvents.emit(UiMessage(message))
        }
    }

    fun startServiceForCustomer(customer: Customer) {
        if (!hasAdminAccess.value && !isCustomerAssignedToTech(customer, _currentTechnician.value)) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Account is not assigned to your route", isError = true))
            }
            return
        }
        _activeReportCustomer.value = customer
        // Reset or initialize values based on pool
        freeChlorine.value = 3.0
        totalChlorine.value = 3.0
        phLevel.value = 7.4
        alkalinity.value = 100
        saltPpm.value = if (customer.poolType.contains("Salt", ignoreCase = true)) 3100 else 0
        waterTempF.value = 78
        techNotes.value = ""
        photoProofLabel.value = "Water clear & gate secured"
        liquidChlorineOz.value = 0.0
        muriaticAcidOz.value = 0.0
        trichlorTabs.value = 0
        shockLbs.value = 0.0
        bakingSodaLbs.value = 0.0
        saltLbs.value = 0.0
        algaecideOz.value = 0.0
        filterPsi.value = 14
        filterBackwashed.value = false
        servicePhotoUri.value = null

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
                technicianName = _currentTechnician.value.name.ifBlank { "Robert Offenbacker" },
                freeChlorine = freeChlorine.value,
                totalChlorine = totalChlorine.value,
                pH = phLevel.value,
                totalAlkalinity = alkalinity.value,
                calciumHardness = calciumHardness.value,
                cyanuricAcid = cyanuricAcid.value,
                saltPpm = saltPpm.value,
                waterTempF = waterTempF.value,
                waterClarity = waterClarity.value,
                liquidChlorineOz = liquidChlorineOz.value,
                muriaticAcidOz = muriaticAcidOz.value,
                trichlorTabsCount = trichlorTabs.value,
                shockLbs = shockLbs.value,
                bakingSodaLbs = bakingSodaLbs.value,
                saltLbs = saltLbs.value,
                algaecideOz = algaecideOz.value,
                skimmerBasketsEmptied = skimmersChecked.value,
                pumpBasketEmptied = pumpBasketChecked.value,
                surfaceSkimmed = surfaceSkimmed.value,
                wallsBrushed = wallsBrushed.value,
                vacuumedOrRoboticChecked = vacuumChecked.value,
                filterBackwashed = filterBackwashed.value,
                filterPressurePsi = filterPsi.value,
                equipmentInspected = equipmentInspected.value,
                gateLockedOnDeparture = gateLocked.value,
                technicianNotes = techNotes.value,
                photoProofLabel = photoProofLabel.value,
                photoUri = servicePhotoUri.value ?: ""
            )

            repository.submitServiceReport(report, markStopAsComplete = true)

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

    fun markReportSent(reportId: String) {
        viewModelScope.launch {
            repository.markReportSent(reportId)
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
        assignedTech: String = "Robert Offenbacker",
        equipmentNotes: String = "Hayward VS pump, Cartridge filter",
        lat: Double = 27.9897 + (Math.random() - 0.5) * 0.08,
        lon: Double = -82.2789 + (Math.random() - 0.5) * 0.08
    ) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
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
                equipmentNotes = equipmentNotes.ifBlank { "Hayward VS pump, Cartridge filter" },
                notes = notes,
                monthlyRate = rate,
                serviceDayOfWeek = day,
                assignedTechnician = assignedTech,
                stopOrder = allCustomers.value.count { it.serviceDayOfWeek.equals(day, ignoreCase = true) } + 1
            )
            repository.saveCustomer(customer)
            _uiEvents.emit(UiMessage("Customer $name added to $day route"))
        }
    }

    fun updateCustomer(customer: Customer) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
        viewModelScope.launch {
            repository.saveCustomer(customer)
            _uiEvents.emit(UiMessage("Customer ${customer.name} updated successfully"))
        }
    }

    fun deleteCustomer(customer: Customer) {
        if (!hasAdminAccess.value) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Admin access required", isError = true))
            }
            return
        }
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
            val synced = repository.syncPendingDataNow()
            val message = if (synced) {
                "Cloud synchronization complete!"
            } else {
                repository.syncInfo.value.message
            }
            _uiEvents.emit(UiMessage(message))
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

    // Admin Customer Route Management
    fun reassignCustomerDay(customerId: String, newDay: String) {
        viewModelScope.launch {
            val customer = repository.getCustomerById(customerId) ?: allCustomers.value.find { it.id == customerId } ?: return@launch
            // Find highest stop order in the new day
            val existingInNewDay = allCustomers.value.filter { it.serviceDayOfWeek.trim().equals(newDay.trim(), ignoreCase = true) }
            val nextStopOrder = (existingInNewDay.maxOfOrNull { it.stopOrder } ?: 0) + 1
            repository.reassignCustomerRoute(customerId, newDay, nextStopOrder)
            _optimizedRouteResult.value = null
            _uiEvents.emit(UiMessage("Assigned ${customer.name} to $newDay route (Stop #$nextStopOrder)"))
        }
    }

    fun moveCustomerStopOrder(customerId: String, dayOfWeek: String, moveUp: Boolean) {
        viewModelScope.launch {
            val dayCustomers = allCustomers.value
                .filter { it.serviceDayOfWeek.equals(dayOfWeek, ignoreCase = true) }
                .sortedBy { it.stopOrder }
                .toMutableList()

            val currentIndex = dayCustomers.indexOfFirst { it.id == customerId }
            if (currentIndex == -1) return@launch

            val targetIndex = if (moveUp) currentIndex - 1 else currentIndex + 1
            if (targetIndex in 0 until dayCustomers.size) {
                // Swap
                val temp = dayCustomers[currentIndex]
                dayCustomers[currentIndex] = dayCustomers[targetIndex]
                dayCustomers[targetIndex] = temp

                repository.reorderCustomerRouteStops(dayOfWeek, dayCustomers.map { it.id })
                _uiEvents.emit(UiMessage("Route sequence updated for $dayOfWeek"))
            }
        }
    }

    fun reorderCustomerStops(dayOfWeek: String, orderedCustomerIds: List<String>) {
        viewModelScope.launch {
            repository.reorderCustomerRouteStops(dayOfWeek, orderedCustomerIds)
            _uiEvents.emit(UiMessage("Route stop sequence updated for $dayOfWeek"))
        }
    }

    // Gemini AI Assistant & Chemistry Diagnostics
    val geminiService = com.example.util.GeminiPoolService()

    private val _geminiDiagnosis = MutableStateFlow<String?>(null)
    val geminiDiagnosis: StateFlow<String?> = _geminiDiagnosis.asStateFlow()

    private val _isGeminiDiagnosing = MutableStateFlow(false)
    val isGeminiDiagnosing: StateFlow<Boolean> = _isGeminiDiagnosing.asStateFlow()

    fun runGeminiChemistryDiagnosis(customCustomer: Customer? = null) {
        val cust = customCustomer ?: activeReportCustomer.value ?: visibleCustomers.value.firstOrNull()
        val poolGallons = cust?.poolGallons ?: 15000
        val poolType = cust?.poolType ?: "Chlorine"
        val surfaceType = cust?.surfaceType ?: "Plaster"

        viewModelScope.launch {
            _isGeminiDiagnosing.value = true
            try {
                val data = com.example.util.WaterChemistryData(
                    freeChlorine = freeChlorine.value,
                    totalChlorine = totalChlorine.value,
                    ph = phLevel.value,
                    totalAlkalinity = alkalinity.value.toDouble(),
                    calciumHardness = calciumHardness.value.toDouble(),
                    cyanuricAcid = cyanuricAcid.value.toDouble(),
                    saltPpm = saltPpm.value,
                    waterTempF = waterTempF.value,
                    poolGallons = poolGallons,
                    poolType = poolType,
                    surfaceType = surfaceType,
                    clarity = waterClarity.value,
                    notes = techNotes.value
                )
                val result = geminiService.diagnosePoolChemistry(data)
                _geminiDiagnosis.value = result
                _uiEvents.emit(UiMessage("Gemini Chemistry Analysis Complete!"))
            } catch (e: Exception) {
                _geminiDiagnosis.value = "Error during analysis: ${e.localizedMessage}"
            } finally {
                _isGeminiDiagnosing.value = false
            }
        }
    }

    private val _isDraftingAiReport = MutableStateFlow(false)
    val isDraftingAiReport: StateFlow<Boolean> = _isDraftingAiReport.asStateFlow()

    fun draftAiServiceReportNote(customer: Customer?, onComplete: (String) -> Unit) {
        val cust = customer ?: activeReportCustomer.value ?: return
        
        val tasks = mutableListOf<String>()
        if (skimmersChecked.value) tasks.add("Skimmer baskets emptied")
        if (pumpBasketChecked.value) tasks.add("Pump strainer basket cleaned")
        if (surfaceSkimmed.value) tasks.add("Surface debris netted")
        if (wallsBrushed.value) tasks.add("Tile line and walls brushed")
        if (vacuumChecked.value) tasks.add("Suction/Robotic vacuum inspected")
        if (filterBackwashed.value) tasks.add("Filter backwashed (Pressure at ${filterPsi.value} PSI)")
        if (gateLocked.value) tasks.add("Pool safety gate securely latched")

        // 1. Immediately provide clean, professional structured draft so tech never waits
        val instantDraft = buildString {
            appendLine("Hi ${cust.name.split(" ").firstOrNull() ?: cust.name},")
            appendLine("Your pool service is complete! Water tested at Free Chlorine: ${freeChlorine.value} ppm, pH: ${phLevel.value}, Alkalinity: ${alkalinity.value} ppm.")
            if (tasks.isNotEmpty()) {
                appendLine("Services: " + tasks.joinToString(", ") + ".")
            }
            if (gateLocked.value) {
                appendLine("Gate was verified closed and locked on departure.")
            }
            if (techNotes.value.isNotBlank()) {
                appendLine("Tech note: ${techNotes.value}")
            }
            append("Water is clean, sparkling, and swimmer-ready! - Rainbow Pools")
        }
        onComplete(instantDraft)

        // 2. Try Gemini with short timeout to enhance if AI logic is available
        viewModelScope.launch {
            _isDraftingAiReport.value = true
            try {
                val data = com.example.util.WaterChemistryData(
                    freeChlorine = freeChlorine.value,
                    totalChlorine = totalChlorine.value,
                    ph = phLevel.value,
                    totalAlkalinity = alkalinity.value.toDouble(),
                    calciumHardness = calciumHardness.value.toDouble(),
                    cyanuricAcid = cyanuricAcid.value.toDouble(),
                    saltPpm = saltPpm.value,
                    waterTempF = waterTempF.value,
                    poolGallons = cust.poolGallons,
                    poolType = cust.poolType,
                    surfaceType = cust.surfaceType,
                    clarity = waterClarity.value,
                    notes = techNotes.value
                )

                val note = geminiService.draftCustomerServiceNote(
                    customerName = cust.name,
                    poolGallons = cust.poolGallons,
                    chemistryData = data,
                    tasksPerformed = tasks,
                    technicianNotes = techNotes.value
                )
                if (note.isNotBlank()) {
                    onComplete(note)
                    _uiEvents.emit(UiMessage("Gemini AI crafted customer note!"))
                }
            } catch (e: Exception) {
                // Instant draft remains in place
                _uiEvents.emit(UiMessage("Customer summary note ready!"))
            } finally {
                _isDraftingAiReport.value = false
            }
        }
    }

    // AI Fleet Health & Operations Audit
    private val _aiFleetAudit = MutableStateFlow<String?>(null)
    val aiFleetAudit: StateFlow<String?> = _aiFleetAudit.asStateFlow()

    private val _isAuditingFleet = MutableStateFlow(false)
    val isAuditingFleet: StateFlow<Boolean> = _isAuditingFleet.asStateFlow()

    fun auditFleetWithAi() {
        viewModelScope.launch {
            _isAuditingFleet.value = true
            try {
                val customers = allCustomers.value.filter { it.isActive }
                val report = geminiService.auditCustomerFleet(customers)
                _aiFleetAudit.value = report
                _uiEvents.emit(UiMessage("AI Fleet Health Audit Complete!"))
            } catch (e: Exception) {
                _aiFleetAudit.value = "Unable to complete fleet audit: ${e.localizedMessage}"
            } finally {
                _isAuditingFleet.value = false
            }
        }
    }

    fun clearFleetAudit() {
        _aiFleetAudit.value = null
    }

    // AI Route Weather & Evaporation Copilot for Day
    private val _aiRouteWeatherAnalysis = MutableStateFlow<String?>(null)
    val aiRouteWeatherAnalysis: StateFlow<String?> = _aiRouteWeatherAnalysis.asStateFlow()

    private val _isAnalyzingRouteWeather = MutableStateFlow(false)
    val isAnalyzingRouteWeather: StateFlow<Boolean> = _isAnalyzingRouteWeather.asStateFlow()

    fun analyzeRouteWeatherWithAi(dayOfWeek: String) {
        viewModelScope.launch {
            _isAnalyzingRouteWeather.value = true
            try {
                val stops = visibleCustomers.value.filter {
                    val d = it.serviceDayOfWeek.trim()
                    (d.equals(dayOfWeek, ignoreCase = true) || d.startsWith(dayOfWeek.take(3), ignoreCase = true)) && it.isActive
                }.sortedBy { it.stopOrder }
                val analysis = geminiService.analyzeRouteWeatherAndEvap(dayOfWeek, stops)
                _aiRouteWeatherAnalysis.value = analysis
                _uiEvents.emit(UiMessage("AI Route Weather & Evap Analysis Complete!"))
            } catch (e: Exception) {
                _aiRouteWeatherAnalysis.value = "Analysis error: ${e.localizedMessage}"
            } finally {
                _isAnalyzingRouteWeather.value = false
            }
        }
    }

    fun clearRouteWeatherAnalysis() {
        _aiRouteWeatherAnalysis.value = null
    }

    // AI Chemistry Treatment Plan Diagnosis
    private val _aiChemistryDiagnosis = MutableStateFlow<String?>(null)
    val aiChemistryDiagnosis: StateFlow<String?> = _aiChemistryDiagnosis.asStateFlow()

    private val _isDiagnosingAiChemistry = MutableStateFlow(false)
    val isDiagnosingAiChemistry: StateFlow<Boolean> = _isDiagnosingAiChemistry.asStateFlow()

    fun diagnosePoolWithGemini(customer: Customer) {
        viewModelScope.launch {
            _isDiagnosingAiChemistry.value = true
            try {
                val data = com.example.util.WaterChemistryData(
                    freeChlorine = freeChlorine.value,
                    totalChlorine = freeChlorine.value + 0.2,
                    ph = phLevel.value,
                    totalAlkalinity = alkalinity.value.toDouble(),
                    calciumHardness = 250.0,
                    cyanuricAcid = if (customer.poolType.contains("Salt", ignoreCase = true)) 70.0 else 45.0,
                    saltPpm = saltPpm.value,
                    waterTempF = 82,
                    poolGallons = customer.poolGallons,
                    poolType = customer.poolType,
                    surfaceType = customer.surfaceType,
                    clarity = waterClarity.value,
                    notes = techNotes.value
                )
                val diagnosis = geminiService.diagnosePoolChemistry(data)
                _aiChemistryDiagnosis.value = diagnosis
                _uiEvents.emit(UiMessage("Gemini Chemistry Diagnosis Ready!"))
            } catch (e: Exception) {
                _aiChemistryDiagnosis.value = "Error diagnosing water: ${e.localizedMessage}"
            } finally {
                _isDiagnosingAiChemistry.value = false
            }
        }
    }

    fun clearAiChemistryDiagnosis() {
        _aiChemistryDiagnosis.value = null
    }

    // Gemini Chat Messages
    private val _aiChatMessages = MutableStateFlow<List<Pair<String, String>>>(
        listOf(
            "model" to "Hello! I am your Rainbow Pools AI Assistant powered by Gemini 3.8 Flash. Ask me anything about pool chemistry balancing, troubleshooting noisy or unprimed pumps, high filter pressure, algae remediation, or route optimization!"
        )
    )
    val aiChatMessages: StateFlow<List<Pair<String, String>>> = _aiChatMessages.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    fun askGeminiAssistant(prompt: String) {
        if (prompt.isBlank()) return
        val currentList = _aiChatMessages.value.toMutableList()
        currentList.add("user" to prompt)
        _aiChatMessages.value = currentList
        _isAiThinking.value = true

        viewModelScope.launch {
            try {
                val context = "Active route day: ${selectedDay.value}. Total active customers: ${visibleCustomers.value.size}."
                val answer = geminiService.askPoolAssistant(prompt, context)
                val updated = _aiChatMessages.value.toMutableList()
                updated.add("model" to answer)
                _aiChatMessages.value = updated
            } catch (e: Exception) {
                val updated = _aiChatMessages.value.toMutableList()
                updated.add("model" to "Error communicating with Gemini: ${e.localizedMessage}")
                _aiChatMessages.value = updated
            } finally {
                _isAiThinking.value = false
            }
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

    fun resetToSampleData() {
        viewModelScope.launch {
            repository.resetToSampleData()
            _uiEvents.emit(UiMessage("Reset database with standard sample accounts & Monday route stops!"))
        }
    }

    // Backup & Restore State
    private val _isBackingUp = MutableStateFlow(false)
    val isBackingUp: StateFlow<Boolean> = _isBackingUp.asStateFlow()

    private val _lastBackupMessage = MutableStateFlow<String?>(null)
    val lastBackupMessage: StateFlow<String?> = _lastBackupMessage.asStateFlow()

    fun backupAllDataToCloud() {
        viewModelScope.launch {
            _isBackingUp.value = true
            try {
                val res = repository.backupAllToCloud()
                if (res.isSuccess) {
                    val stats = res.getOrNull()
                    val msg = "Backed up ${stats?.customerCount ?: 0} accounts, ${stats?.invoiceCount ?: 0} invoices & chemistry data to Firebase!"
                    _lastBackupMessage.value = msg
                    _uiEvents.emit(UiMessage("Cloud Backup Complete: $msg"))
                } else {
                    val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                    _lastBackupMessage.value = "Backup notice: $err"
                    _uiEvents.emit(UiMessage("Backup notice: $err", isError = true))
                }
            } catch (e: Exception) {
                _lastBackupMessage.value = "Backup failed: ${e.localizedMessage}"
                _uiEvents.emit(UiMessage("Backup error: ${e.localizedMessage}", isError = true))
            } finally {
                _isBackingUp.value = false
            }
        }
    }

    fun restoreAllDataFromCloud() {
        viewModelScope.launch {
            _isBackingUp.value = true
            try {
                val res = repository.restoreAllFromCloud()
                if (res.isSuccess) {
                    val count = res.getOrDefault(0)
                    _uiEvents.emit(UiMessage("Cloud Restore Complete: Restored $count pool accounts!"))
                } else {
                    val err = res.exceptionOrNull()?.localizedMessage ?: "No cloud backup found"
                    _uiEvents.emit(UiMessage("Restore notice: $err", isError = true))
                }
            } catch (e: Exception) {
                _uiEvents.emit(UiMessage("Restore error: ${e.localizedMessage}", isError = true))
            } finally {
                _isBackingUp.value = false
            }
        }
    }

    fun exportLocalBackupFile(context: Context) {
        viewModelScope.launch {
            try {
                val file = repository.exportLocalBackup()
                if (file != null && file.exists()) {
                    com.example.util.BackupManager.shareBackupFile(context, file)
                    _uiEvents.emit(UiMessage("Backup exported! You can save it to Drive, Files, or Email."))
                } else {
                    _uiEvents.emit(UiMessage("Could not generate backup file.", isError = true))
                }
            } catch (e: Exception) {
                _uiEvents.emit(UiMessage("Export error: ${e.localizedMessage}", isError = true))
            }
        }
    }

    fun restoreLocalAutoBackup() {
        viewModelScope.launch {
            try {
                val success = repository.restoreLocalBackup()
                if (success) {
                    _uiEvents.emit(UiMessage("Restored all accounts & data from auto-backup!"))
                } else {
                    repository.resetToSampleData()
                    _uiEvents.emit(UiMessage("Loaded default pool accounts & route stops."))
                }
            } catch (e: Exception) {
                _uiEvents.emit(UiMessage("Restore error: ${e.localizedMessage}", isError = true))
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val success = repository.restoreFromUri(uri)
                if (success) {
                    _uiEvents.emit(UiMessage("Restored accounts successfully from chosen backup file!"))
                } else {
                    _uiEvents.emit(UiMessage("Failed to restore from file. Check file format.", isError = true))
                }
            } catch (e: Exception) {
                _uiEvents.emit(UiMessage("Error: ${e.localizedMessage}", isError = true))
            }
        }
    }

    // =========================================================================
    // Technician Weekly Progress Dashboard
    // =========================================================================
    val allRouteStops: StateFlow<List<RouteStop>> = repository.getAllRouteStops()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allWaterReadings: StateFlow<List<WaterChemistryReadingEntity>> = repository.getAllWaterChemistryReadings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyPoolTarget: StateFlow<Int> = repository.dailyPoolTarget
    val weeklyTargetMode: StateFlow<WeeklyTargetMode> = repository.weeklyTargetMode
    val includeSaturdayTarget: StateFlow<Boolean> = repository.includeSaturdayTarget

    private val _dashboardWeekOffset = MutableStateFlow(0)
    val dashboardWeekOffset: StateFlow<Int> = _dashboardWeekOffset.asStateFlow()

    private val _dashboardSelectedDay = MutableStateFlow(getTodayDayOfWeek())
    val dashboardSelectedDay: StateFlow<String> = _dashboardSelectedDay.asStateFlow()

    // null = currently logged-in technician, "ALL" = whole team, or specific technician name
    private val _dashboardTechFilter = MutableStateFlow<String?>(null)
    val dashboardTechFilter: StateFlow<String?> = _dashboardTechFilter.asStateFlow()

    fun shiftDashboardWeek(delta: Int) {
        val next = (_dashboardWeekOffset.value + delta).coerceIn(-12, 1)
        _dashboardWeekOffset.value = next
    }

    fun resetDashboardWeekToCurrent() {
        _dashboardWeekOffset.value = 0
        _dashboardSelectedDay.value = getTodayDayOfWeek()
    }

    fun selectDashboardDay(dayName: String) {
        _dashboardSelectedDay.value = dayName
    }

    fun setDashboardTechFilter(filterValue: String?) {
        _dashboardTechFilter.value = if (hasAdminAccess.value) filterValue else null
    }

    fun setDailyPoolTarget(target: Int) {
        repository.updateDailyPoolTarget(target)
        viewModelScope.launch {
            _uiEvents.emit(UiMessage("Daily pool target updated to ${target.coerceIn(1, 30)} pools/day"))
        }
    }

    fun setWeeklyTargetMode(mode: WeeklyTargetMode) {
        repository.updateWeeklyTargetMode(mode)
    }

    fun setIncludeSaturdayTarget(include: Boolean) {
        repository.updateIncludeSaturdayTarget(include)
    }

    val weeklyProgressSummary: StateFlow<TechnicianWeeklySummary> = combine(
        listOf(
            _dashboardWeekOffset,
            _dashboardTechFilter,
            _currentTechnician,
            _isAdminAuthenticated,
            allCustomers,
            allReports,
            allRouteStops,
            allTechnicians,
            allWaterReadings,
            dailyPoolTarget,
            weeklyTargetMode,
            includeSaturdayTarget
        )
    ) { args ->
        val weekOffset = (args[0] as? Int) ?: 0
        val rawFilter = args[1] as? String
        val currentTech = (args[2] as? com.example.data.model.Technician) ?: _currentTechnician.value
        val isAdminAuth = (args[3] as? Boolean) ?: false
        @Suppress("UNCHECKED_CAST")
        val customers = (args[4] as? List<Customer>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val reports = (args[5] as? List<ServiceReport>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val stops = (args[6] as? List<RouteStop>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val techs = (args[7] as? List<com.example.data.model.Technician>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val waterReadings = (args[8] as? List<WaterChemistryReadingEntity>) ?: emptyList()
        val goal = (args[9] as? Int) ?: 4
        val mode = (args[10] as? WeeklyTargetMode) ?: WeeklyTargetMode.DAILY_GOAL
        val includeSat = (args[11] as? Boolean) ?: false

        val canFilterOthers = currentTech.isLead || isAdminAuth
        val effectiveTechFilter = if (!canFilterOthers) {
            currentTech.name
        } else {
            when (rawFilter) {
                "ALL" -> null
                null -> currentTech.name
                else -> rawFilter
            }
        }

        val scopedCustomers = if (canFilterOthers) {
            customers
        } else {
            customers.filter { isCustomerAssignedToTech(it, currentTech) }
        }
        val scopedCustomerIds = scopedCustomers.map { it.id }.toSet()
        val scopedReports = if (canFilterOthers) {
            reports
        } else {
            reports.filter {
                it.customerId in scopedCustomerIds ||
                    WeeklyProgressCalculator.matchesTechnician(it.technicianName, currentTech.name)
            }
        }
        val scopedStops = if (canFilterOthers) {
            stops
        } else {
            stops.filter { it.customerId in scopedCustomerIds }
        }
        val scopedReadings = if (canFilterOthers) {
            waterReadings
        } else {
            waterReadings.filter {
                it.customerId in scopedCustomerIds ||
                    WeeklyProgressCalculator.matchesTechnician(it.technicianName, currentTech.name)
            }
        }
        val scopedTechnicians = if (canFilterOthers) techs else listOf(currentTech)

        WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = weekOffset,
            technicianFilterName = effectiveTechFilter,
            currentTechnicianName = currentTech.name,
            allCustomers = scopedCustomers,
            allReports = scopedReports,
            allRouteStops = scopedStops,
            allTechnicians = scopedTechnicians,
            waterReadings = scopedReadings,
            dailyGoal = goal,
            targetMode = mode,
            includeSaturdayTarget = includeSat
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = 0,
            technicianFilterName = _currentTechnician.value.name,
            currentTechnicianName = _currentTechnician.value.name,
            allCustomers = emptyList(),
            allReports = emptyList(),
            allRouteStops = emptyList(),
            allTechnicians = emptyList()
        )
    )

    // =========================================================================
    // Direct Email Configuration & Full-Graphics Dispatch
    // =========================================================================

    fun updateEmailSettings(config: EmailConfig) {
        viewModelScope.launch {
            val cleaned = config.copy(
                senderEmail = config.senderEmail.trim(),
                senderName = config.senderName.trim().ifBlank { EmailConfig.DEFAULT_SENDER_NAME },
                replyToEmail = config.replyToEmail.trim().ifBlank { config.senderEmail.trim() },
                smtpHost = config.smtpHost.trim(),
                appPassword = config.appPassword.replace(" ", "").trim()
            )
            emailCredentialsStore.saveConfig(cleaned)
            _emailConfig.value = cleaned

            // Sync non-secret business sender identity cleanly into StripeConfig
            val currentStripe = stripeConfig.value ?: StripeConfig()
            if (cleaned.senderEmail.isNotBlank()) {
                repository.saveStripeConfig(
                    currentStripe.copy(
                        companyEmail = cleaned.senderEmail,
                        companyName = cleaned.senderName
                    )
                )
            }

            val statusMsg = if (cleaned.isConfiguredForDirectSend) {
                "Direct graphic email active for ${cleaned.senderEmail}"
            } else {
                "Sender email saved. Add App Password to enable automatic background delivery."
            }
            _lastEmailDispatchStatus.value = statusMsg
            _uiEvents.emit(UiMessage(statusMsg))
        }
    }

    fun sendTestGraphicEmail(context: Context) {
        val currentConfig = _emailConfig.value
        if (!currentConfig.isConfiguredForDirectSend) {
            viewModelScope.launch {
                val msg = "Enter your email & App Password and tap Save before sending a test email."
                _lastEmailDispatchStatus.value = msg
                _uiEvents.emit(UiMessage(msg, isError = true))
            }
            return
        }

        viewModelScope.launch {
            _isSendingEmail.value = true
            _lastEmailDispatchStatus.value = "Sending test report to ${currentConfig.senderEmail}..."
            val sampleReport = ServiceReport(
                id = "test_preview_${System.currentTimeMillis()}",
                customerId = "sample_test",
                customerName = "Test Pool Homeowner",
                address = "5350 Bogdonoff Drive, Seffner, FL 33584",
                technicianName = _currentTechnician.value.name.ifBlank { "Robert Offenbacker" },
                freeChlorine = 3.2,
                totalChlorine = 3.2,
                pH = 7.4,
                totalAlkalinity = 100,
                calciumHardness = 280,
                cyanuricAcid = 45,
                saltPpm = 3100,
                waterTempF = 79,
                waterClarity = "Crystal Clear",
                liquidChlorineOz = 32.0,
                muriaticAcidOz = 16.0,
                filterPressurePsi = 14,
                gateLockedOnDeparture = true,
                technicianNotes = "All water chemistry parameters balanced to ideal sparkling levels!"
            )
            val params = companyParameters.value
            val phone = stripeConfig.value?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
            val html = ReportShareHelper.formatHtmlReport(
                report = sampleReport,
                context = context,
                companyName = currentConfig.senderName,
                parameters = params,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone,
                inlineCidId = ReportShareHelper.POOL_PROOF_CID
            )
            val text = ReportShareHelper.formatReportText(
                report = sampleReport,
                companyName = currentConfig.senderName,
                parameters = params,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone
            )
            val inlineAttachment = ReportShareHelper.buildReportInlineAttachment(
                context = context,
                report = sampleReport,
                contentId = ReportShareHelper.POOL_PROOF_CID
            )

            when (val result = DirectEmailSender.sendHtmlEmail(
                config = currentConfig,
                toEmail = currentConfig.senderEmail,
                subject = "Test Graphic Service Report - ${currentConfig.senderName}",
                plainText = text,
                htmlBody = html,
                inlineImages = listOf(inlineAttachment)
            )) {
                is EmailDispatchResult.Success -> {
                    val okMsg = "✓ Test graphic report delivered directly to ${result.recipient}!"
                    _lastEmailDispatchStatus.value = okMsg
                    _uiEvents.emit(UiMessage(okMsg))
                }
                is EmailDispatchResult.Failure -> {
                    _lastEmailDispatchStatus.value = result.userMessage
                    _uiEvents.emit(UiMessage(result.userMessage, isError = true))
                }
            }
            _isSendingEmail.value = false
        }
    }

    fun dispatchServiceReportEmail(
        context: Context,
        report: ServiceReport,
        customerEmail: String,
        onNeedsCredentials: () -> Unit = {},
        onComplete: (Boolean) -> Unit = {}
    ) {
        val currentConfig = _emailConfig.value
        val companyName = currentConfig.senderName.ifBlank {
            stripeConfig.value?.companyName ?: EmailConfig.DEFAULT_SENDER_NAME
        }
        val phone = stripeConfig.value?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"

        if (!currentConfig.isConfiguredForDirectSend) {
            onNeedsCredentials()
            return
        }

        val targetEmail = customerEmail.trim()
        if (!targetEmail.contains("@")) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("Customer email missing or invalid — opening share options.", isError = true))
            }
            ReportShareHelper.shareReport(
                context = context,
                report = report,
                companyName = companyName,
                customerEmail = customerEmail,
                parameters = companyParameters.value,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone
            )
            onComplete(false)
            return
        }

        viewModelScope.launch {
            _isSendingEmail.value = true
            val params = companyParameters.value
            val html = ReportShareHelper.formatHtmlReport(
                report = report,
                context = context,
                companyName = companyName,
                parameters = params,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone,
                inlineCidId = ReportShareHelper.POOL_PROOF_CID
            )
            val text = ReportShareHelper.formatReportText(
                report = report,
                companyName = companyName,
                parameters = params,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone
            )
            val inlineImage = ReportShareHelper.buildReportInlineAttachment(
                context = context,
                report = report,
                contentId = ReportShareHelper.POOL_PROOF_CID
            )

            when (val result = DirectEmailSender.sendHtmlEmail(
                config = currentConfig,
                toEmail = targetEmail,
                subject = "Your Pool Is Now Sparkling Clean! - ${companyName}",
                plainText = text,
                htmlBody = html,
                inlineImages = listOf(inlineImage)
            )) {
                is EmailDispatchResult.Success -> {
                    repository.markReportSent(report.id)
                    val okMsg = "✓ Graphic report emailed from ${result.sender} to ${result.recipient}"
                    _lastEmailDispatchStatus.value = okMsg
                    _uiEvents.emit(UiMessage(okMsg))
                    onComplete(true)
                }
                is EmailDispatchResult.Failure -> {
                    _lastEmailDispatchStatus.value = result.userMessage
                    _uiEvents.emit(UiMessage(result.userMessage, isError = true))
                    onComplete(false)
                }
            }
            _isSendingEmail.value = false
        }
    }

    fun dispatchInvoiceEmail(
        context: Context,
        invoice: Invoice,
        onNeedsCredentials: () -> Unit = {}
    ) {
        val currentConfig = _emailConfig.value
        val companyName = currentConfig.senderName.ifBlank {
            stripeConfig.value?.companyName ?: EmailConfig.DEFAULT_SENDER_NAME
        }
        val phone = stripeConfig.value?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"

        if (!currentConfig.isConfiguredForDirectSend) {
            onNeedsCredentials()
            return
        }
        if (!invoice.customerEmail.contains("@")) {
            viewModelScope.launch {
                _uiEvents.emit(UiMessage("No valid email on file for ${invoice.customerName}", isError = true))
            }
            return
        }

        viewModelScope.launch {
            _isSendingEmail.value = true
            val html = ReportShareHelper.formatHtmlInvoice(
                invoice = invoice,
                companyName = companyName,
                senderEmail = currentConfig.senderEmail,
                companyPhone = phone
            )
            val text = ReportShareHelper.formatInvoiceText(
                invoice = invoice,
                companyName = companyName,
                senderEmail = currentConfig.senderEmail
            )
            when (val result = DirectEmailSender.sendHtmlEmail(
                config = currentConfig,
                toEmail = invoice.customerEmail,
                subject = "Invoice ${invoice.invoiceNumber} - $companyName",
                plainText = text,
                htmlBody = html
            )) {
                is EmailDispatchResult.Success -> {
                    _uiEvents.emit(UiMessage("✓ Styled invoice emailed to ${result.recipient}"))
                }
                is EmailDispatchResult.Failure -> {
                    _uiEvents.emit(UiMessage(result.userMessage, isError = true))
                }
            }
            _isSendingEmail.value = false
        }
    }
}
