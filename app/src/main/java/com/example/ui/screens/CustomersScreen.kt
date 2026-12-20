package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.MoreVert
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.WorkOrder
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.AccountsTableHeader
import com.example.ui.components.AccountsTableRow
import com.example.ui.components.AccountsTableSortColumn
import com.example.ui.components.PoolEquipmentSelectorSection
import com.example.ui.components.routeDaySortIndex
import com.example.util.PoolHealthEngine
import com.example.util.PoolHealthTier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CustomerSearchIndexEntry(
    val customer: Customer,
    val fields: CustomerSearchFields,
    val dayLower: String,
    val isSalt: Boolean,
    val hasGate: Boolean
)

internal data class CustomerSearchFields(
    val nameLower: String,
    val nameWords: List<String>,
    val addressLower: String,
    val addressWords: List<String>,
    val techLower: String,
    val techWords: List<String>,
    val phoneLower: String,
    val phoneDigits: String,
    val gateCodeLower: String,
    val emailLocalLower: String,
    val emailFullLower: String,
    val allWords: List<String>,
    val primaryHaystack: String,
    val fullHaystack: String,
    val nameInitials: String = "",
    val serviceDayLower: String = "",
    val monthlyRate: Double = 0.0,
    val hasGate: Boolean = false,
    val hasPet: Boolean = false
)

private fun extractSearchWords(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val words = ArrayList<String>(8)
    var start = -1
    for (i in text.indices) {
        val ch = text[i]
        if (ch.isLetterOrDigit()) {
            if (start == -1) start = i
        } else if (start != -1) {
            words.add(text.substring(start, i))
            start = -1
        }
    }
    if (start != -1) words.add(text.substring(start))
    return words
}

private fun extractSearchDigits(text: String): String {
    if (text.isBlank()) return ""
    val sb = StringBuilder(text.length)
    for (ch in text) {
        if (ch.isDigit()) sb.append(ch)
    }
    return sb.toString()
}

private fun searchEditDistance(a: String, b: String, maxDist: Int): Int {
    val al = a.length
    val bl = b.length
    if (kotlin.math.abs(al - bl) > maxDist) return maxDist + 1
    if (a == b) return 0
    val prev2 = IntArray(bl + 1)
    val prev1 = IntArray(bl + 1) { it }
    val curr = IntArray(bl + 1)
    for (i in 1..al) {
        curr[0] = i
        var rowMin = i
        val ai = a[i - 1]
        for (j in 1..bl) {
            val cost = if (ai == b[j - 1]) 0 else 1
            var v = minOf(prev1[j] + 1, curr[j - 1] + 1, prev1[j - 1] + cost)
            if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == b[j - 1]) {
                v = minOf(v, prev2[j - 2] + 1)
            }
            curr[j] = v
            if (v < rowMin) rowMin = v
        }
        if (rowMin > maxDist) return maxDist + 1
        for (j in 0..bl) {
            prev2[j] = prev1[j]
            prev1[j] = curr[j]
        }
    }
    return prev1[bl]
}

private val SEARCH_WEEKDAY_ALIASES = mapOf(
    "mon" to "monday", "monday" to "monday",
    "tue" to "tuesday", "tues" to "tuesday", "tuesday" to "tuesday",
    "wed" to "wednesday", "weds" to "wednesday", "wednesday" to "wednesday",
    "thu" to "thursday", "thur" to "thursday", "thurs" to "thursday", "thursday" to "thursday",
    "fri" to "friday", "friday" to "friday",
    "sat" to "saturday", "saturday" to "saturday",
    "sun" to "sunday", "sunday" to "sunday"
)

private val PET_HINT_REGEX = Regex("\\b(dog|dogs|pet|pets|bark|bite|pup|hound)\\b", RegexOption.IGNORE_CASE)
private val RATE_OPERATOR_REGEX = Regex("^\\$?(>=|<=|>|<)\\$?(\\d+(?:\\.\\d+)?)$")

internal fun buildCustomerSearchFields(
    name: String,
    address: String,
    phone: String,
    email: String,
    assignedTechnician: String,
    gateCode: String,
    notes: String = "",
    poolType: String = "",
    serviceDayOfWeek: String = "",
    monthlyRate: Double = 0.0
): CustomerSearchFields {
    val nameLower = name.trim().lowercase(Locale.US)
    val addressLower = address.trim().lowercase(Locale.US)
    val phoneLower = phone.trim().lowercase(Locale.US)
    val phoneDigits = extractSearchDigits(phone)
    val emailFullLower = email.trim().lowercase(Locale.US)
    val emailLocalLower = emailFullLower.substringBefore('@', missingDelimiterValue = emailFullLower)
    val techLower = assignedTechnician.trim().lowercase(Locale.US)
    val gateCodeLower = gateCode.trim().lowercase(Locale.US)
    val notesLower = notes.trim().lowercase(Locale.US)
    val poolTypeLower = poolType.trim().lowercase(Locale.US)
    val serviceDayLower = serviceDayOfWeek.trim().lowercase(Locale.US)

    val nameWords = extractSearchWords(nameLower)
    val addressWords = extractSearchWords(addressLower)
    val techWords = extractSearchWords(techLower)
    val nameInitials = nameWords.mapNotNull { it.firstOrNull() }.joinToString("")
    val allWords = ArrayList<String>(nameWords.size + addressWords.size + techWords.size + 4).apply {
        addAll(nameWords)
        addAll(addressWords)
        addAll(techWords)
        addAll(extractSearchWords(gateCodeLower))
        addAll(extractSearchWords(emailLocalLower))
    }

    val primaryHaystack = buildString(196) {
        append(nameLower); append(' ')
        append(addressLower); append(' ')
        append(phoneLower); append(' ')
        append(phoneDigits); append(' ')
        append(gateCodeLower); append(' ')
        append(emailLocalLower); append(' ')
        append(techLower); append(' ')
        append(poolTypeLower); append(' ')
        append(serviceDayLower); append(' ')
        append(notesLower)
    }
    val fullHaystack = if (emailFullLower.isNotEmpty() && emailFullLower != emailLocalLower) {
        "$primaryHaystack $emailFullLower"
    } else {
        primaryHaystack
    }
    val hasGate = gateCodeLower.isNotBlank() && gateCodeLower != "none" && gateCodeLower != "open"
    val hasPet = PET_HINT_REGEX.containsMatchIn(notesLower)

    return CustomerSearchFields(
        nameLower = nameLower,
        nameWords = nameWords,
        addressLower = addressLower,
        addressWords = addressWords,
        techLower = techLower,
        techWords = techWords,
        phoneLower = phoneLower,
        phoneDigits = phoneDigits,
        gateCodeLower = gateCodeLower,
        emailLocalLower = emailLocalLower,
        emailFullLower = emailFullLower,
        allWords = allWords,
        primaryHaystack = primaryHaystack,
        fullHaystack = fullHaystack,
        nameInitials = nameInitials,
        serviceDayLower = serviceDayLower,
        monthlyRate = monthlyRate,
        hasGate = hasGate,
        hasPet = hasPet
    )
}

/**
 * Scores a customer against a user search query with smart operators, initials, and typo-tolerant fuzzy matching.
 * Returns -1 when the customer does not match, 0..5 for exact/prefix/contains matches (lower = stronger),
 * or 6 for fuzzy/initials/smart-operator matches.
 * Avoids false positives from email domains (e.g. typing "g" will not match every "@gmail.com" client).
 */
internal fun scoreCustomerSearch(fields: CustomerSearchFields, rawQuery: String): Int {
    val trimmed = rawQuery.trim().lowercase(Locale.US)
    if (trimmed.isEmpty()) return 0

    val tokens = trimmed.split(' ', '\t', '\n').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return 0

    var usedFuzzyOrOperator = false
    val plainTokens = ArrayList<String>(tokens.size)
    val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date()).lowercase(Locale.US)

    for (token in tokens) {
        // 1. Direct gate code operator: #3309
        if (token.startsWith('#') && token.length >= 2) {
            val codePart = token.substring(1)
            if (!fields.hasGate || !fields.gateCodeLower.contains(codePart)) return -1
            usedFuzzyOrOperator = true
            continue
        }
        // 2. Technician operator: tech:alex or by:robert
        if ((token.startsWith("tech:") || token.startsWith("by:")) && token.substringAfter(':').isNotBlank()) {
            val techTarget = token.substringAfter(':')
            if (!fields.techLower.contains(techTarget)) return -1
            usedFuzzyOrOperator = true
            continue
        }
        // 3. Route day operator: day:mon / today
        if (token.startsWith("day:")) {
            val rawDay = token.substringAfter(':')
            val mappedDay = if (rawDay == "today") todayName else SEARCH_WEEKDAY_ALIASES[rawDay]
            if (mappedDay != null) {
                if (fields.serviceDayLower != mappedDay) return -1
                usedFuzzyOrOperator = true
                continue
            }
        }
        if (token == "today") {
            if (fields.serviceDayLower.isNotEmpty() && fields.serviceDayLower != todayName) return -1
            if (fields.serviceDayLower.isEmpty()) return -1
            usedFuzzyOrOperator = true
            continue
        }
        // 4. Monthly rate comparison operator: >200, $<150, >=180
        val rateMatch = RATE_OPERATOR_REGEX.matchEntire(token)
        if (rateMatch != null) {
            val op = rateMatch.groupValues[1]
            val target = rateMatch.groupValues[2].toDoubleOrNull() ?: return -1
            val ok = when (op) {
                ">" -> fields.monthlyRate > target
                "<" -> fields.monthlyRate in 0.01..target && fields.monthlyRate < target
                ">=" -> fields.monthlyRate >= target
                "<=" -> fields.monthlyRate > 0.0 && fields.monthlyRate <= target
                else -> false
            }
            if (!ok) return -1
            usedFuzzyOrOperator = true
            continue
        }
        // 5. Natural quick keywords ("gate", "pet", "dog")
        if (token == "gate" || token == "gates") {
            if (!fields.hasGate) return -1
            usedFuzzyOrOperator = true
            continue
        }
        if (token == "pet" || token == "pets" || token == "dog" || token == "dogs") {
            if (!fields.hasPet) return -1
            usedFuzzyOrOperator = true
            continue
        }

        plainTokens.add(token)
        val matchedExact = when {
            token.contains('@') || token.contains('.') -> fields.fullHaystack.contains(token)
            token.length == 1 -> {
                val ch = token[0]
                if (ch.isDigit()) {
                    fields.allWords.any { it.startsWith(token) } ||
                        fields.phoneDigits.contains(token) ||
                        fields.gateCodeLower.contains(token)
                } else {
                    fields.allWords.any { it.startsWith(token) }
                }
            }
            else -> {
                val tokenDigits = extractSearchDigits(token)
                fields.primaryHaystack.contains(token) ||
                    (tokenDigits.length >= 3 && fields.phoneDigits.contains(tokenDigits))
            }
        }
        if (matchedExact) continue

        // 6. Initials match (e.g., "ro" -> Robert Offenbacker)
        if (token.length in 2..4 && token.all { it.isLetter() } && fields.nameInitials.startsWith(token)) {
            usedFuzzyOrOperator = true
            continue
        }

        // 7. Typo-tolerant Damerau-Levenshtein fuzzy match for 4+ character words
        var fuzzyHit = false
        if (token.length >= 4 && !token.contains('@')) {
            val maxDist = if (token.length >= 7) 2 else 1
            for (word in fields.allWords) {
                if (word.length < 3) continue
                val probe = if (word.length > token.length + 2) word.substring(0, token.length + 1) else word
                if (searchEditDistance(token, probe, maxDist) <= maxDist) {
                    fuzzyHit = true
                    break
                }
            }
        }
        if (fuzzyHit) {
            usedFuzzyOrOperator = true
            continue
        }

        return -1
    }

    if (plainTokens.isEmpty()) return 5
    val firstToken = plainTokens[0]
    val exactScore = when {
        fields.nameLower.startsWith(trimmed) -> 0
        fields.nameWords.any { it.startsWith(trimmed) } ||
            plainTokens.all { tok -> fields.nameWords.any { it.startsWith(tok) } } -> 1
        trimmed.length >= 2 && fields.nameLower.contains(trimmed) -> 2
        fields.addressWords.any { it.startsWith(firstToken) } ||
            (trimmed.length >= 2 && fields.addressLower.contains(trimmed)) -> 3
        fields.techWords.any { it.startsWith(firstToken) } ||
            (trimmed.length >= 2 && fields.techLower.contains(trimmed)) -> 4
        else -> 5
    }
    return if (usedFuzzyOrOperator && exactScore == 5) 6 else exactScore
}

internal fun buildCustomerSearchHaystack(customer: Customer): String = buildString(160) {
    append(customer.name.lowercase())
    append(' ')
    append(customer.address.lowercase())
    append(' ')
    append(customer.notes.lowercase())
    append(' ')
    append(customer.phone.lowercase())
    append(' ')
    append(customer.gateCode.lowercase())
    append(' ')
    append(customer.email.lowercase().substringBefore('@'))
    append(' ')
    append(customer.assignedTechnician.lowercase())
    append(' ')
    append(customer.poolType.lowercase())
}

internal fun matchesSearchTokens(haystackLower: String, queryTokens: List<String>): Boolean {
    if (queryTokens.isEmpty()) return true
    for (token in queryTokens) {
        if (!haystackLower.contains(token)) return false
    }
    return true
}

private val customerCardDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
}

private val customerProfileDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    viewModel: MainViewModel,
    onStartService: (Customer) -> Unit,
    hasAdminAccess: Boolean = true,
    modifier: Modifier = Modifier
) {
    val allCustomers by viewModel.visibleCustomers.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val allInvoices by viewModel.allInvoices.collectAsState()
    val allWorkOrders by viewModel.visibleWorkOrders.collectAsState()
    val allBodiesOfWater by viewModel.allBodiesOfWater.collectAsState()
    val allPoolEquipment by viewModel.allPoolEquipment.collectAsState()
    val biFinancialConfig by viewModel.biFinancialConfig.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val chemicalInventory by viewModel.chemicalInventory.collectAsState()
    val aiFleetAudit by viewModel.aiFleetAudit.collectAsState()
    val isAuditingFleet by viewModel.isAuditingFleet.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedDayFilter by remember { mutableStateOf("ALL") }
    var selectedSystemFilter by remember { mutableStateOf("ALL") } // ALL, SALT, CHLORINE, GATE
    var sortColumn by remember { mutableStateOf(AccountsTableSortColumn.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var showSmartSearchHints by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val screenContext = LocalContext.current

    val voiceSearchLauncher = rememberLauncherForActivityResult(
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

    var showAddDialog by remember { mutableStateOf(false) }
    var customerToEdit by remember { mutableStateOf<Customer?>(null) }
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }
    var selectedProfileCustomer by remember { mutableStateOf<Customer?>(null) }
    var smsDialogTarget by remember { mutableStateOf<Customer?>(null) }
    var showBulkSmsDialog by remember { mutableStateOf(false) }
    val pendingEditCustomer by viewModel.pendingEditCustomer.collectAsState()

    androidx.compose.runtime.LaunchedEffect(pendingEditCustomer) {
        if (pendingEditCustomer != null) {
            customerToEdit = pendingEditCustomer
            viewModel.clearPendingEditCustomer()
        }
    }

    val daysOfWeek = remember {
        listOf("ALL", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    }

    val reportsByCustomerId = remember(allReports) {
        allReports.groupBy { it.customerId }
    }

    val healthByCustomerId = remember(allCustomers, reportsByCustomerId) {
        allCustomers.associate { cust ->
            cust.id to PoolHealthEngine.evaluateCustomerHealth(
                customer = cust,
                reports = reportsByCustomerId[cust.id].orEmpty()
            )
        }
    }
    val attentionCount = remember(healthByCustomerId) {
        healthByCustomerId.values.count { it.tier == PoolHealthTier.ATTENTION }
    }

    // Pre-computed search index rebuilt only when customer list changes (O(1) keystroke cost)
    val searchIndex = remember(allCustomers) {
        allCustomers.map { c ->
            CustomerSearchIndexEntry(
                customer = c,
                fields = buildCustomerSearchFields(
                    name = c.name,
                    address = c.address,
                    phone = c.phone,
                    email = c.email,
                    assignedTechnician = c.assignedTechnician,
                    gateCode = c.gateCode,
                    notes = c.notes,
                    poolType = c.poolType,
                    serviceDayOfWeek = c.serviceDayOfWeek,
                    monthlyRate = c.monthlyRate
                ),
                dayLower = c.serviceDayOfWeek.lowercase(),
                isSalt = c.poolType.contains("salt", ignoreCase = true),
                hasGate = c.gateCode.isNotBlank()
            )
        }
    }

    val filteredCustomers = remember(
        searchIndex,
        searchQuery,
        selectedDayFilter,
        selectedSystemFilter,
        sortColumn,
        sortAscending,
        healthByCustomerId
    ) {
        val dayTarget = if (selectedDayFilter == "ALL") "" else selectedDayFilter.lowercase()
        val hasQuery = searchQuery.isNotBlank()
        val scored = ArrayList<Pair<Int, Customer>>(searchIndex.size)
        for (entry in searchIndex) {
            if (dayTarget.isNotEmpty() && entry.dayLower != dayTarget) continue
            val matchesSystem = when (selectedSystemFilter) {
                "SALT" -> entry.isSalt
                "CHLORINE" -> !entry.isSalt
                "GATE" -> entry.hasGate
                "ATTENTION" -> healthByCustomerId[entry.customer.id]?.tier == PoolHealthTier.ATTENTION
                else -> true
            }
            if (!matchesSystem) continue
            val score = if (hasQuery) scoreCustomerSearch(entry.fields, searchQuery) else 0
            if (score >= 0) {
                scored.add(score to entry.customer)
            }
        }
        val baseComparator: Comparator<Customer> = when (sortColumn) {
            AccountsTableSortColumn.NAME -> compareBy<Customer> { it.name.lowercase(Locale.US) }
            AccountsTableSortColumn.ROUTE -> compareBy<Customer> { routeDaySortIndex(it.serviceDayOfWeek) }
                .thenBy { it.stopOrder }
                .thenBy { it.name.lowercase(Locale.US) }
            AccountsTableSortColumn.RATE -> compareBy<Customer> { it.monthlyRate }
                .thenBy { it.name.lowercase(Locale.US) }
        }
        val orderedComparator = if (sortAscending) baseComparator else baseComparator.reversed()
        if (hasQuery && scored.size > 1) {
            scored.sortWith(compareBy<Pair<Int, Customer>> { it.first }.thenBy(orderedComparator) { it.second })
        } else if (scored.size > 1) {
            scored.sortWith(compareBy(orderedComparator) { it.second })
        }
        scored.map { it.second }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "customers_search_bar", contentType = "search_bar") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    // Smart Search Bar (48dp accessible touch height, fuzzy + natural operators + zero-permission voice)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                        border = BorderStroke(
                            1.dp,
                            if (searchQuery.isNotBlank() || showSmartSearchHints) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("customer_search_field")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 12.dp, end = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search accounts",
                                modifier = Modifier.size(18.dp),
                                tint = if (searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                ),
                                decorationBox = { innerTextField ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "Smart search: name, #gate, today, pet, >180...",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (searchQuery.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.padding(end = 2.dp)
                                ) {
                                    Text(
                                        text = "${filteredCustomers.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("customer_search_clear_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSmartSearchHints = !showSmartSearchHints },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("customer_smart_search_hints_btn")
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "Toggle smart search shortcuts",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (showSmartSearchHints) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak pool name, gate code, or smart filter")
                                        }
                                        voiceSearchLauncher.launch(intent)
                                    }.onFailure {
                                        Toast.makeText(screenContext, "Voice search not available on this device", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("customer_search_voice_btn")
                            ) {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = "Voice search",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSmartSearchHints) {
                        val smartChips = remember {
                            listOf(
                                "Today's Route" to "today",
                                "Gate Codes" to "gate",
                                "Pet Alerts" to "pet",
                                "Rate >$180" to ">180",
                                "Saltwater" to "salt"
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_smart_query_chips")
                        ) {
                            items(smartChips, key = { it.second }) { (label, queryToken) ->
                                FilterChip(
                                    selected = searchQuery.trim().equals(queryToken, ignoreCase = true),
                                    onClick = {
                                        searchQuery = if (searchQuery.trim().equals(queryToken, ignoreCase = true)) "" else queryToken
                                    },
                                    label = { Text(label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // Route Day Filters
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("customer_day_filter_row")
                ) {
                    items(daysOfWeek, key = { it }) { day ->
                        FilterChip(
                            selected = selectedDayFilter == day,
                            onClick = { selectedDayFilter = day },
                            label = { Text(day) },
                            modifier = Modifier.testTag("cust_filter_chip_$day")
                        )
                    }
                }
            }

            // Quick Pool System & Access Filter Pills
            item {
                val systemOptions = buildList {
                    add("ALL" to "All Systems")
                    if (attentionCount > 0) add("ATTENTION" to "Chem Alert ($attentionCount)")
                    add("SALT" to "Saltwater")
                    add("CHLORINE" to "Chlorine")
                    add("GATE" to "Has Gate Code")
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("customer_system_filter_row")
                ) {
                    items(systemOptions, key = { it.first }) { (key, label) ->
                        val selected = selectedSystemFilter == key
                        Surface(
                            onClick = { selectedSystemFilter = key },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.testTag("cust_system_chip_$key")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pool Accounts (${filteredCustomers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { showBulkSmsDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("open_sms_alerts_button")
                        ) {
                            Icon(
                                Icons.Default.Sms,
                                contentDescription = "Open SMS Alerts",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "SMS Alerts",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (hasAdminAccess) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMER_MANAGEMENT) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("open_admin_customer_management_btn")
                            ) {
                                Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Admin CRM",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            FilledTonalButton(
                                onClick = { viewModel.auditFleetWithAi() },
                                enabled = !isAuditingFleet,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("ai_fleet_audit_btn")
                            ) {
                                if (isAuditingFleet) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Auditing...",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "AI Audit",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // AI Fleet Operations Audit Card
            if (aiFleetAudit != null) {
                item {
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("ai_fleet_audit_card"),
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gemini AI Fleet Chemistry Audit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                }
                                IconButton(onClick = { viewModel.clearFleetAudit() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiFleetAudit ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("empty_customers_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No Pool Customers Found", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (hasAdminAccess) {
                                Text(
                                    "Did your app update or reset? Easily recover your backed up pool accounts below:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.restoreAllDataFromCloud() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("empty_restore_cloud_btn"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("From Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }

                                    FilledTonalButton(
                                        onClick = { viewModel.restoreLocalAutoBackup() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("empty_restore_backup_btn"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Auto-Backup", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedButton(
                                    onClick = { viewModel.resetToSampleData() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("empty_load_sample_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore Standard Sample Accounts & Routes", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Text(
                                    "No matching pool stops found for this filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "accounts_table_header", contentType = "accounts_table_header") {
                    AccountsTableHeader(
                        hasAdminAccess = hasAdminAccess,
                        sortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onToggleSort = { column ->
                            if (sortColumn == column) {
                                sortAscending = !sortAscending
                            } else {
                                sortColumn = column
                                sortAscending = column != AccountsTableSortColumn.RATE
                            }
                        }
                    )
                }
                itemsIndexed(
                    items = filteredCustomers,
                    key = { _, c -> c.id },
                    contentType = { _, _ -> "account_table_row" }
                ) { index, customer ->
                    val customerReports = reportsByCustomerId[customer.id].orEmpty()
                    AccountsTableRow(
                        customer = customer,
                        visitCount = customerReports.size,
                        index = index,
                        isLast = index == filteredCustomers.lastIndex,
                        hasAdminAccess = hasAdminAccess,
                        onRowClick = { selectedProfileCustomer = customer },
                        onStartService = { onStartService(customer) },
                        onOpenPortal = { viewModel.openCustomerPortal(customer) },
                        onEdit = { customerToEdit = customer },
                        onDelete = { customerToDelete = customer },
                        onSendSms = { smsDialogTarget = customer },
                        onLogWaterChemistry = { viewModel.openWaterChemistryForCustomer(customer) },
                        onCreateInvoice = {
                            viewModel.createInvoice(
                                customerId = customer.id,
                                customerName = customer.name,
                                customerEmail = customer.email,
                                amount = customer.monthlyRate,
                                description = "Monthly Pool Maintenance & Chemical Service"
                            )
                        },
                        healthScore = healthByCustomerId[customer.id]
                    )
                }
            }
        }

        // Add Customer FAB (Admin only)
        if (hasAdminAccess) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 16.dp, end = 16.dp)
                    .testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Customer")
            }
        }
    }

    val activeTechnicians = remember(allTechnicians) { allTechnicians.filter { it.isActive } }

    // Add Customer Dialog
    if (hasAdminAccess && showAddDialog) {
        CustomerEditDialog(
            customer = null,
            title = "Add Rainbow Pools Customer",
            technicians = activeTechnicians,
            onDismiss = { showAddDialog = false },
            onSave = { updated ->
                viewModel.createNewCustomer(
                    name = updated.name,
                    phone = updated.phone,
                    email = updated.email,
                    address = updated.address,
                    gallons = updated.poolGallons,
                    poolType = updated.poolType,
                    surfaceType = updated.surfaceType,
                    rate = updated.monthlyRate,
                    day = updated.serviceDayOfWeek,
                    gateCode = updated.gateCode,
                    petWarning = updated.petWarning,
                    notes = updated.notes,
                    assignedTech = updated.assignedTechnician,
                    equipmentNotes = updated.equipmentNotes
                )
                showAddDialog = false
            }
        )
    }

    // Edit Customer Dialog
    if (hasAdminAccess && customerToEdit != null) {
        CustomerEditDialog(
            customer = customerToEdit,
            title = "Edit Customer Account",
            technicians = activeTechnicians,
            onDismiss = { customerToEdit = null },
            onSave = { updated ->
                viewModel.updateCustomer(updated)
                customerToEdit = null
            }
        )
    }

    // Delete Confirmation Dialog
    if (hasAdminAccess) {
        customerToDelete?.let { cust ->
            AlertDialog(
            onDismissRequest = { customerToDelete = null },
            title = { Text("Delete Customer Record", fontWeight = FontWeight.Bold) },
            text = {
                Text("Are you sure you want to delete ${cust.name}? This will remove their service route stops and profile from the Rainbow Pools platform.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomer(cust)
                        customerToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Customer")
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
        }
    }

    // Customer Full Profile Dialog
    selectedProfileCustomer?.let { selectedCustomer ->
        val customerBodies = remember(allBodiesOfWater, selectedCustomer.id) {
            allBodiesOfWater.filter { it.customerId == selectedCustomer.id }
        }
        val customerEquipment = remember(allPoolEquipment, selectedCustomer.id) {
            allPoolEquipment.filter { it.customerId == selectedCustomer.id }
        }
        val dayCustomers = remember(allCustomers, selectedCustomer.serviceDayOfWeek) {
            allCustomers.filter {
                it.isActive && it.serviceDayOfWeek.trim().equals(selectedCustomer.serviceDayOfWeek.trim(), ignoreCase = true)
            }
        }
        CustomerProfileDialog(
            customer = selectedCustomer,
            serviceReports = allReports.filter { it.customerId == selectedCustomer.id },
            technicians = activeTechnicians,
            hasAdminAccess = hasAdminAccess,
            dayCustomers = dayCustomers,
            chemicalInventory = chemicalInventory,
            onUpdateMonthlyRate = { newRate ->
                viewModel.updateCustomerMonthlyRate(selectedCustomer.id, newRate)
                selectedProfileCustomer = selectedCustomer.copy(monthlyRate = newRate)
            },
            financialConfig = biFinancialConfig,
            onSaveServiceFrequency = { freq ->
                viewModel.updateCustomerServiceFrequency(selectedCustomer.id, freq)
            },
            customerEquipment = customerEquipment,
            currentTechnicianName = currentTech.name,
            onSaveEquipment = { eq -> viewModel.savePoolEquipment(eq) },
            onDeleteEquipment = { eq -> viewModel.deletePoolEquipment(eq) },
            onScanEquipmentDataPlate = { bmp -> viewModel.scanEquipmentDataPlate(bmp) },
            onCreateWorkOrderForEquipment = { eq, issue ->
                viewModel.createWorkOrderForEquipment(selectedCustomer, eq, issue)
            },
            onBuildEstimateForEquipment = { eq ->
                val c = selectedCustomer
                selectedProfileCustomer = null
                viewModel.openIntelligentEstimator(customer = c, equipment = eq)
            },
            customerInvoices = allInvoices.filter { it.customerId == selectedCustomer.id },
            customerWorkOrders = allWorkOrders.filter { it.customerId == selectedCustomer.id },
            bodiesOfWater = customerBodies,
            onSaveBodyOfWater = { body -> viewModel.saveBodyOfWater(body) },
            onDeleteBodyOfWater = { body -> viewModel.deleteBodyOfWater(body) },
            onOpenInvoice = { inv ->
                selectedProfileCustomer = null
                viewModel.navigateTo(NavigationDestination.INVOICES)
            },
            onOpenWorkOrder = { wo ->
                selectedProfileCustomer = null
                viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES)
            },
            onDismiss = { selectedProfileCustomer = null },
            onStartService = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                onStartService(c)
            },
            onEdit = {
                customerToEdit = selectedCustomer
                selectedProfileCustomer = null
            },
            onOpenPortal = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                viewModel.openCustomerPortal(c)
            },
            onSendSms = {
                smsDialogTarget = selectedCustomer
            },
            onAssignTechnician = { techName ->
                viewModel.assignTechnicianToCustomer(selectedCustomer.id, techName)
                selectedProfileCustomer = selectedCustomer.copy(assignedTechnician = techName)
            },
            onReassignDay = { newDay ->
                viewModel.reassignCustomerDay(selectedCustomer.id, newDay)
                selectedProfileCustomer = selectedCustomer.copy(serviceDayOfWeek = newDay)
            },
            onLogWaterChemistry = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                viewModel.openWaterChemistryForCustomer(c)
            }
        )
    }

    if (smsDialogTarget != null || showBulkSmsDialog) {
        val target = smsDialogTarget
        com.example.ui.components.SmsAlertComposerDialog(
            initialRecipientName = target?.name.orEmpty(),
            initialRecipientPhone = target?.phone.orEmpty(),
            initialAudience = "customer",
            initialDayOfWeek = target?.serviceDayOfWeek?.ifBlank {
                if (selectedDayFilter != "ALL") selectedDayFilter else "Monday"
            } ?: (if (selectedDayFilter != "ALL") selectedDayFilter else "Monday"),
            initialAddress = target?.address.orEmpty(),
            customers = allCustomers,
            technicians = activeTechnicians,
            allowBulkModes = hasAdminAccess && target == null,
            onDismiss = {
                smsDialogTarget = null
                showBulkSmsDialog = false
            }
        )
    }
}

data class CustomerVisualTheme(
    val variantId: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val gradient: Brush,
    val cardTint: Color,
    val lightContainer: Color,
    val onContainer: Color,
    val accentBadgeBg: Color,
    val poolIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val poolTypeLabel: String,
    val borderColor: Color = primaryColor,
    val accentStripe: Color = secondaryColor
)

fun getCustomerVisualTheme(
    customer: Customer,
    isDark: Boolean = false,
    themeMode: com.example.ui.theme.AppThemeMode = com.example.ui.theme.AppThemeMode.AUTO
): CustomerVisualTheme {
    return buildCustomerVisualTheme(
        keySeed = customer.id.ifBlank { "${customer.name}_${customer.address}" },
        poolType = customer.poolType,
        surfaceType = customer.surfaceType,
        poolGallons = customer.poolGallons,
        isDark = isDark,
        themeMode = themeMode
    )
}

fun buildCustomerVisualTheme(
    keySeed: String,
    poolType: String,
    surfaceType: String,
    poolGallons: Int,
    isDark: Boolean = false,
    themeMode: com.example.ui.theme.AppThemeMode = com.example.ui.theme.AppThemeMode.AUTO
): CustomerVisualTheme {
    val labelAndIcon = when {
        poolType.contains("Salt", ignoreCase = true) -> Icons.Default.Water to "Saltwater"
        poolType.contains("Mineral", ignoreCase = true) -> Icons.Default.Spa to "Mineral"
        poolGallons >= 20000 -> Icons.Default.Pool to "Estate Pool"
        surfaceType.contains("Pebble", ignoreCase = true) -> Icons.Default.Waves to "Pebble"
        else -> Icons.Default.WaterDrop to "Chlorine"
    }

    // Deterministic per-customer palette index combined with pool specialty so adjacent cards pop cleanly
    val rawHash = kotlin.math.abs(keySeed.hashCode())
    val traitOffset = when {
        poolType.contains("Salt", ignoreCase = true) -> 0
        poolType.contains("Mineral", ignoreCase = true) -> 3
        poolGallons >= 20000 -> 2
        surfaceType.contains("Pebble", ignoreCase = true) -> 4
        else -> 1
    }
    val paletteIndex = (rawHash + traitOffset) % 6

    val base = when (themeMode) {
        com.example.ui.theme.AppThemeMode.EMERALD_OASIS -> when (paletteIndex) {
            0 -> CustomerVisualTheme(
                variantId = "emerald_lagoon",
                primaryColor = Color(0xFF059669),
                secondaryColor = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF10B981))),
                cardTint = Color(0xFFECFDF5),
                lightContainer = Color(0xFFD1FAE5),
                onContainer = Color(0xFF065F46),
                accentBadgeBg = Color(0xFF6EE7B7),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            1 -> CustomerVisualTheme(
                variantId = "seafoam_teal",
                primaryColor = Color(0xFF0D9488),
                secondaryColor = Color(0xFF2DD4BF),
                gradient = Brush.linearGradient(listOf(Color(0xFF134E4A), Color(0xFF0D9488), Color(0xFF14B8A6))),
                cardTint = Color(0xFFF0FDFA),
                lightContainer = Color(0xFFCCFBF1),
                onContainer = Color(0xFF115E59),
                accentBadgeBg = Color(0xFF5EEAD4),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            2 -> CustomerVisualTheme(
                variantId = "jade_canopy",
                primaryColor = Color(0xFF047857),
                secondaryColor = Color(0xFF10B981),
                gradient = Brush.linearGradient(listOf(Color(0xFF022C22), Color(0xFF047857), Color(0xFF0D9488))),
                cardTint = Color(0xFFECFDF5),
                lightContainer = Color(0xFFA7F3D0),
                onContainer = Color(0xFF064E3B),
                accentBadgeBg = Color(0xFF34D399),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            3 -> CustomerVisualTheme(
                variantId = "pine_reef",
                primaryColor = Color(0xFF15803D),
                secondaryColor = Color(0xFF4ADE80),
                gradient = Brush.linearGradient(listOf(Color(0xFF14532D), Color(0xFF15803D), Color(0xFF16A34A))),
                cardTint = Color(0xFFF0FDF4),
                lightContainer = Color(0xFFDCFCE7),
                onContainer = Color(0xFF166534),
                accentBadgeBg = Color(0xFF86EFAC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            4 -> CustomerVisualTheme(
                variantId = "mint_cove",
                primaryColor = Color(0xFF0F766E),
                secondaryColor = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF042F2E), Color(0xFF0F766E), Color(0xFF059669))),
                cardTint = Color(0xFFF0FDFA),
                lightContainer = Color(0xFFCCFBF1),
                onContainer = Color(0xFF0F766E),
                accentBadgeBg = Color(0xFF6EE7B7),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            else -> CustomerVisualTheme(
                variantId = "coastal_cypress",
                primaryColor = Color(0xFF0E7490),
                secondaryColor = Color(0xFF2DD4BF),
                gradient = Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF0E7490), Color(0xFF10B981))),
                cardTint = Color(0xFFECFEFF),
                lightContainer = Color(0xFFCFFAFE),
                onContainer = Color(0xFF155E75),
                accentBadgeBg = Color(0xFF5EEAD4),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
        }

        com.example.ui.theme.AppThemeMode.SUNSET_CORAL -> when (paletteIndex) {
            0 -> CustomerVisualTheme(
                variantId = "sunset_coral",
                primaryColor = Color(0xFFEA580C),
                secondaryColor = Color(0xFFFB923C),
                gradient = Brush.linearGradient(listOf(Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFF97316))),
                cardTint = Color(0xFFFFF7ED),
                lightContainer = Color(0xFFFFEDD5),
                onContainer = Color(0xFF9A3412),
                accentBadgeBg = Color(0xFFFDBA74),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            1 -> CustomerVisualTheme(
                variantId = "golden_amber",
                primaryColor = Color(0xFFD97706),
                secondaryColor = Color(0xFFFBBF24),
                gradient = Brush.linearGradient(listOf(Color(0xFF78350F), Color(0xFFD97706), Color(0xFFF59E0B))),
                cardTint = Color(0xFFFFFBEB),
                lightContainer = Color(0xFFFEF3C7),
                onContainer = Color(0xFF92400E),
                accentBadgeBg = Color(0xFFFCD34D),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            2 -> CustomerVisualTheme(
                variantId = "terracotta_ember",
                primaryColor = Color(0xFFC2410C),
                secondaryColor = Color(0xFFF97316),
                gradient = Brush.linearGradient(listOf(Color(0xFF431407), Color(0xFFC2410C), Color(0xFFD97706))),
                cardTint = Color(0xFFFFF7ED),
                lightContainer = Color(0xFFFED7AA),
                onContainer = Color(0xFF7C2D12),
                accentBadgeBg = Color(0xFFFB923C),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            3 -> CustomerVisualTheme(
                variantId = "crimson_dusk",
                primaryColor = Color(0xFFE11D48),
                secondaryColor = Color(0xFFFB7185),
                gradient = Brush.linearGradient(listOf(Color(0xFF881337), Color(0xFFE11D48), Color(0xFFF97316))),
                cardTint = Color(0xFFFFF1F2),
                lightContainer = Color(0xFFFFE4E6),
                onContainer = Color(0xFF9F1239),
                accentBadgeBg = Color(0xFFFDA4AF),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            4 -> CustomerVisualTheme(
                variantId = "sunburst_apricot",
                primaryColor = Color(0xFFB45309),
                secondaryColor = Color(0xFFFB923C),
                gradient = Brush.linearGradient(listOf(Color(0xFF451A03), Color(0xFFB45309), Color(0xFFEA580C))),
                cardTint = Color(0xFFFFFBEB),
                lightContainer = Color(0xFFFEF3C7),
                onContainer = Color(0xFF78350F),
                accentBadgeBg = Color(0xFFFDBA74),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            else -> CustomerVisualTheme(
                variantId = "warm_copper",
                primaryColor = Color(0xFFDC2626),
                secondaryColor = Color(0xFFF59E0B),
                gradient = Brush.linearGradient(listOf(Color(0xFF7F1D1D), Color(0xFFC2410C), Color(0xFFF59E0B))),
                cardTint = Color(0xFFFEF2F2),
                lightContainer = Color(0xFFFFEDD5),
                onContainer = Color(0xFF991B1B),
                accentBadgeBg = Color(0xFFFCD34D),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
        }

        com.example.ui.theme.AppThemeMode.OBSIDIAN_CARBON -> when (paletteIndex) {
            0 -> CustomerVisualTheme(
                variantId = "obsidian_emerald",
                primaryColor = Color(0xFF10B981),
                secondaryColor = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF064E3B), Color(0xFF10B981))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF065F46),
                onContainer = Color(0xFF6EE7B7),
                accentBadgeBg = Color(0xFF6EE7B7),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            1 -> CustomerVisualTheme(
                variantId = "carbon_teal",
                primaryColor = Color(0xFF14B8A6),
                secondaryColor = Color(0xFF2DD4BF),
                gradient = Brush.linearGradient(listOf(Color(0xFF0B0F15), Color(0xFF115E59), Color(0xFF0D9488))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF134E4A),
                onContainer = Color(0xFF5EEAD4),
                accentBadgeBg = Color(0xFF5EEAD4),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            2 -> CustomerVisualTheme(
                variantId = "graphite_mint",
                primaryColor = Color(0xFF059669),
                secondaryColor = Color(0xFF6EE7B7),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF1F2937), Color(0xFF059669))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF064E3B),
                onContainer = Color(0xFFA7F3D0),
                accentBadgeBg = Color(0xFFA7F3D0),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            3 -> CustomerVisualTheme(
                variantId = "onyx_aqua",
                primaryColor = Color(0xFF0EA5E9),
                secondaryColor = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF0C4A6E), Color(0xFF0D9488))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF0F2942),
                onContainer = Color(0xFF7DD3FC),
                accentBadgeBg = Color(0xFF7DD3FC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            4 -> CustomerVisualTheme(
                variantId = "midnight_jade",
                primaryColor = Color(0xFF22C55E),
                secondaryColor = Color(0xFF4ADE80),
                gradient = Brush.linearGradient(listOf(Color(0xFF070B0F), Color(0xFF14532D), Color(0xFF16A34A))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF14532D),
                onContainer = Color(0xFF86EFAC),
                accentBadgeBg = Color(0xFF86EFAC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            else -> CustomerVisualTheme(
                variantId = "titanium_emerald",
                primaryColor = Color(0xFF0D9488),
                secondaryColor = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF1E293B), Color(0xFF0F766E))),
                cardTint = Color(0xFF121821),
                lightContainer = Color(0xFF134E4A),
                onContainer = Color(0xFF6EE7B7),
                accentBadgeBg = Color(0xFF6EE7B7),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
        }

        com.example.ui.theme.AppThemeMode.DEEP_REEF -> when (paletteIndex) {
            0 -> CustomerVisualTheme(
                variantId = "twilight_indigo",
                primaryColor = Color(0xFF6366F1),
                secondaryColor = Color(0xFF818CF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF13113C), Color(0xFF3730A3), Color(0xFF6366F1))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF312E81),
                onContainer = Color(0xFFC7D2FE),
                accentBadgeBg = Color(0xFFC7D2FE),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            1 -> CustomerVisualTheme(
                variantId = "bioluminescent_cyan",
                primaryColor = Color(0xFF0891B2),
                secondaryColor = Color(0xFF22D3EE),
                gradient = Brush.linearGradient(listOf(Color(0xFF13113C), Color(0xFF155E75), Color(0xFF06B6D4))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF164E63),
                onContainer = Color(0xFF67E8F9),
                accentBadgeBg = Color(0xFF67E8F9),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            2 -> CustomerVisualTheme(
                variantId = "royal_violet",
                primaryColor = Color(0xFF7C3AED),
                secondaryColor = Color(0xFFA78BFA),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1042), Color(0xFF5B21B6), Color(0xFF7C3AED))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF4C1D95),
                onContainer = Color(0xFFDDD6FE),
                accentBadgeBg = Color(0xFFDDD6FE),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            3 -> CustomerVisualTheme(
                variantId = "abyssal_amethyst",
                primaryColor = Color(0xFF9333EA),
                secondaryColor = Color(0xFFC084FC),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF6B21A8), Color(0xFF6366F1))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF581C87),
                onContainer = Color(0xFFE9D5FF),
                accentBadgeBg = Color(0xFFE9D5FF),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            4 -> CustomerVisualTheme(
                variantId = "electric_reef",
                primaryColor = Color(0xFF4F46E5),
                secondaryColor = Color(0xFF22D3EE),
                gradient = Brush.linearGradient(listOf(Color(0xFF0E1026), Color(0xFF312E81), Color(0xFF0891B2))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF312E81),
                onContainer = Color(0xFFA5B4FC),
                accentBadgeBg = Color(0xFF67E8F9),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            else -> CustomerVisualTheme(
                variantId = "deep_ultramarine",
                primaryColor = Color(0xFF4338CA),
                secondaryColor = Color(0xFFA5B4FC),
                gradient = Brush.linearGradient(listOf(Color(0xFF13113C), Color(0xFF4338CA), Color(0xFF7C3AED))),
                cardTint = Color(0xFF171A38),
                lightContainer = Color(0xFF312E81),
                onContainer = Color(0xFFC7D2FE),
                accentBadgeBg = Color(0xFFA5B4FC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
        }

        else -> when (paletteIndex) {
            0 -> CustomerVisualTheme(
                variantId = "ocean_cerulean",
                primaryColor = Color(0xFF0284C7),
                secondaryColor = Color(0xFF38BDF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF0C4A6E), Color(0xFF0284C7), Color(0xFF38BDF8))),
                cardTint = Color(0xFFF0F9FF),
                lightContainer = Color(0xFFE0F2FE),
                onContainer = Color(0xFF075985),
                accentBadgeBg = Color(0xFF7DD3FC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            1 -> CustomerVisualTheme(
                variantId = "royal_sapphire",
                primaryColor = Color(0xFF1D4ED8),
                secondaryColor = Color(0xFF60A5FA),
                gradient = Brush.linearGradient(listOf(Color(0xFF0B2562), Color(0xFF1D4ED8), Color(0xFF3B82F6))),
                cardTint = Color(0xFFEFF6FF),
                lightContainer = Color(0xFFDBEAFE),
                onContainer = Color(0xFF1E3A8A),
                accentBadgeBg = Color(0xFF93C5FD),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            2 -> CustomerVisualTheme(
                variantId = "pacific_azure",
                primaryColor = Color(0xFF0369A1),
                secondaryColor = Color(0xFF0EA5E9),
                gradient = Brush.linearGradient(listOf(Color(0xFF082F49), Color(0xFF0369A1), Color(0xFF0EA5E9))),
                cardTint = Color(0xFFF0F9FF),
                lightContainer = Color(0xFFBAE6FD),
                onContainer = Color(0xFF0C4A6E),
                accentBadgeBg = Color(0xFF38BDF8),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            3 -> CustomerVisualTheme(
                variantId = "reef_indigo",
                primaryColor = Color(0xFF4338CA),
                secondaryColor = Color(0xFF818CF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF3730A3), Color(0xFF4F46E5))),
                cardTint = Color(0xFFEEF2FF),
                lightContainer = Color(0xFFE0E7FF),
                onContainer = Color(0xFF312E81),
                accentBadgeBg = Color(0xFFA5B4FC),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            4 -> CustomerVisualTheme(
                variantId = "biscayne_cobalt",
                primaryColor = Color(0xFF2563EB),
                secondaryColor = Color(0xFF06B6D4),
                gradient = Brush.linearGradient(listOf(Color(0xFF172554), Color(0xFF1E40AF), Color(0xFF0284C7))),
                cardTint = Color(0xFFEFF6FF),
                lightContainer = Color(0xFFDBEAFE),
                onContainer = Color(0xFF1E40AF),
                accentBadgeBg = Color(0xFF67E8F9),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
            else -> CustomerVisualTheme(
                variantId = "twilight_amethyst",
                primaryColor = Color(0xFF4F46E5),
                secondaryColor = Color(0xFF38BDF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF312E81), Color(0xFF2563EB))),
                cardTint = Color(0xFFF1F5F9),
                lightContainer = Color(0xFFE0E7FF),
                onContainer = Color(0xFF1E3A8A),
                accentBadgeBg = Color(0xFF93C5FD),
                poolIcon = labelAndIcon.first,
                poolTypeLabel = labelAndIcon.second
            )
        }
    }

    return if (isDark) {
        base.copy(
            cardTint = base.primaryColor.copy(alpha = 0.24f),
            lightContainer = base.primaryColor.copy(alpha = 0.34f),
            onContainer = base.accentBadgeBg,
            borderColor = base.secondaryColor,
            accentStripe = base.accentBadgeBg
        )
    } else {
        base.copy(
            borderColor = base.primaryColor,
            accentStripe = base.secondaryColor
        )
    }
}

fun getCustomerInitials(name: String): String {
    val parts = name.trim()
        .split(Regex("\\s+"))
        .map { it.filter { ch -> ch.isLetterOrDigit() } }
        .filter { it.isNotBlank() && !it.equals("and", ignoreCase = true) }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "RP"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerManageCard(
    customer: Customer,
    serviceReports: List<ServiceReport>,
    hasAdminAccess: Boolean = true,
    onCardClick: () -> Unit = {},
    onStartService: () -> Unit,
    onOpenPortal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSendSms: () -> Unit = {},
    onLogWaterChemistry: () -> Unit = {},
    onCreateInvoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val theme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons, isDark, themeMode) {
        getCustomerVisualTheme(customer, isDark, themeMode)
    }
    val initials = getCustomerInitials(customer.name)
    var expanded by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val dateFormat = remember { customerCardDateFormat.get() ?: SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        border = BorderStroke(2.5.dp, theme.borderColor.copy(alpha = if (isDark) 0.88f else 0.92f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_card_${customer.id}")
    ) {
        Column(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    listOf(
                        theme.cardTint,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
        ) {
            // Signature Jewel-Toned Aquatic Gradient Header Band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.gradient)
                    .clickable { onCardClick() }
                    .padding(horizontal = 13.dp, vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Double-ringed Customer Initials Crest
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.2f),
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                lineHeight = 20.sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (hasAdminAccess) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF5BD02)
                            ) {
                                Text(
                                    text = "$${customer.monthlyRate.toInt()}/mo",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF0B2562),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = customer.address,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            ),
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Crisp Luminous Header-to-Body Accent Rule
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(theme.accentStripe, Color(0xFFF5BD02), theme.accentStripe)
                        )
                    )
            )

            Column(modifier = Modifier.padding(12.dp)) {
                // Elevated Inner Technical Spec Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.25.dp, theme.borderColor.copy(alpha = if (isDark) 0.48f else 0.42f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Pool Type & Volume Signature Pill
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = theme.lightContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = theme.poolIcon,
                                    contentDescription = null,
                                    tint = theme.onContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${theme.poolTypeLabel} • ${customer.poolGallons / 1000}k gal",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = theme.onContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Route & Stop Chip
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = theme.lightContainer
                        ) {
                            Text(
                                text = "${customer.serviceDayOfWeek.take(3)} • Stop #${customer.stopOrder}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = theme.onContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        // Surface Type Chip
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = "${customer.surfaceType} • ${"%,d".format(customer.poolGallons)} gal",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        // Gate Code Pill
                        if (customer.gateCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = customer.gateCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Assigned Tech Badge (high-contrast in both Light & Dark themes)
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (isDark) theme.lightContainer else theme.cardTint,
                            border = BorderStroke(
                                1.dp,
                                if (isDark) theme.onContainer.copy(alpha = 0.35f) else theme.primaryColor.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Badge,
                                    contentDescription = null,
                                    tint = theme.onContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = customer.assignedTechnician.split(" ").firstOrNull() ?: "Tech",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = theme.onContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Pet Warning Alert Box
                if (customer.petWarning.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFF3E0),
                        border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pets,
                                contentDescription = "Pet Warning",
                                tint = Color(0xFFE65100),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = customer.petWarning,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFBF360C),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = theme.borderColor.copy(alpha = if (isDark) 0.28f else 0.20f)
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Tactile 2-Tier Action Bar: roomy primary buttons on Row 1, crisp quick tools on Row 2
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onStartService,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("service_customer_button_${customer.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Assignment,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Service Pool",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = onCardClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("view_profile_btn_${customer.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Profile",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                com.example.util.IntentSafety.safeDialPhone(context, customer.phone)
                            },
                            border = BorderStroke(1.25.dp, theme.borderColor.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Phone,
                                contentDescription = "Call Customer",
                                tint = theme.onContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Call",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onSendSms,
                            border = BorderStroke(1.25.dp, theme.borderColor.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("text_customer_button_${customer.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sms,
                                contentDescription = "Text Customer",
                                tint = theme.onContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Text",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (hasAdminAccess) {
                            OutlinedButton(
                                onClick = onEdit,
                                border = BorderStroke(1.25.dp, theme.borderColor.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("edit_customer_button_${customer.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Customer",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onCreateInvoice,
                                border = BorderStroke(1.25.dp, theme.borderColor.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Paid,
                                    contentDescription = "Create Invoice",
                                    tint = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Bill",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(42.dp)
                                    .testTag("delete_customer_button_${customer.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Customer",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = expanded) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Text(
                            text = "Equipment: ${customer.equipmentNotes}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = { showHistory = !showHistory },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("toggle_history_button_${customer.id}"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (showHistory) "Hide Visit History" else "View Visit History (${serviceReports.size} visits)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Service History Timeline
                        AnimatedVisibility(visible = showHistory) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                Text(
                                    text = "Service Report History (${serviceReports.size} visits)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (serviceReports.isEmpty()) {
                                    Text(
                                        text = "No past service reports recorded yet for this pool.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                } else {
                                    serviceReports.take(3).forEach { rep ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = dateFormat.format(Date(rep.serviceTimestamp)),
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Text(
                                                        text = rep.waterClarity,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "FC: ${rep.freeChlorine} ppm • pH: ${rep.pH} • TA: ${rep.totalAlkalinity} ppm • PSI: ${rep.filterPressurePsi}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (rep.technicianNotes.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "\"${rep.technicianNotes}\"",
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
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "Hide details & history" else "View equipment & history",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerEditDialog(
    customer: Customer?,
    title: String,
    technicians: List<com.example.data.model.Technician> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var name by remember { mutableStateOf(customer?.name ?: "") }
    var phone by remember { mutableStateOf(customer?.phone ?: "") }
    var email by remember { mutableStateOf(customer?.email ?: "") }
    var address by remember { mutableStateOf(customer?.address ?: "") }
    var resolvedLat by remember {
        mutableStateOf(
            customer?.latitude?.takeIf {
                !com.example.util.AddressAutocompleteService.isMissingOrDefaultCoordinate(it, customer.longitude)
            }
        )
    }
    var resolvedLon by remember {
        mutableStateOf(
            customer?.longitude?.takeIf {
                !com.example.util.AddressAutocompleteService.isMissingOrDefaultCoordinate(customer.latitude, it)
            }
        )
    }
    var resolvedSource by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf(customer?.notes ?: "") }
    var gallonsText by remember { mutableStateOf((customer?.poolGallons ?: 15000).toString()) }
    var poolType by remember { mutableStateOf(customer?.poolType ?: "Chlorine") }
    var surfaceType by remember { mutableStateOf(customer?.surfaceType ?: "Plaster") }
    var equipmentNotes by remember { mutableStateOf(customer?.equipmentNotes ?: "Hayward pump, Cartridge filter") }
    var rateText by remember { mutableStateOf((customer?.monthlyRate ?: 165.0).toString()) }
    var day by remember { mutableStateOf(customer?.serviceDayOfWeek ?: "Monday") }
    var assignedTech by remember { mutableStateOf(customer?.assignedTechnician ?: "Robert Offenbacker") }
    var gateCode by remember { mutableStateOf(customer?.gateCode ?: "") }
    var petWarning by remember { mutableStateOf(customer?.petWarning ?: "") }
    var propertyType by remember { mutableStateOf(customer?.propertyType ?: "RESIDENTIAL") }
    var commercialFacilityName by remember { mutableStateOf(customer?.commercialFacilityName ?: "") }
    var pumpRoomCode by remember { mutableStateOf(customer?.pumpRoomCode ?: "") }

    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val poolTypes = listOf("Chlorine", "Saltwater", "Mineral")
    val surfaceTypes = listOf("Plaster", "Pebble", "Fiberglass", "Vinyl")

    var dayExpanded by remember { mutableStateOf(false) }
    var poolTypeExpanded by remember { mutableStateOf(false) }
    var surfaceExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Customer Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cust_input_name")
                    )
                }
                item {
                    com.example.ui.components.AddressAutocompleteField(
                        address = address,
                        onAddressChange = { next ->
                            address = next
                            resolvedLat = null
                            resolvedLon = null
                            resolvedSource = null
                        },
                        onLocationResolved = { formatted, lat, lon, source ->
                            address = formatted
                            resolvedLat = lat
                            resolvedLon = lon
                            resolvedSource = source
                        },
                        label = "Service Address *",
                        verifiedLatitude = resolvedLat,
                        verifiedLongitude = resolvedLon,
                        verifiedSource = resolvedSource,
                        testTag = "cust_input_address"
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Property Classification",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = propertyType.equals("RESIDENTIAL", ignoreCase = true),
                                onClick = { propertyType = "RESIDENTIAL" },
                                label = { Text("Residential") },
                                modifier = Modifier.weight(1f).testTag("residential_property_toggle")
                            )
                            FilterChip(
                                selected = propertyType.equals("COMMERCIAL", ignoreCase = true),
                                onClick = { propertyType = "COMMERCIAL" },
                                label = { Text("Commercial / HOA") },
                                modifier = Modifier.weight(1f).testTag("commercial_property_toggle")
                            )
                        }
                    }
                }
                if (propertyType.equals("COMMERCIAL", ignoreCase = true)) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = commercialFacilityName,
                                onValueChange = { commercialFacilityName = it },
                                label = { Text("Facility / HOA Name") },
                                placeholder = { Text("e.g., Sunset Palms Aquatic Center") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f).testTag("commercial_facility_name_input")
                            )
                            OutlinedTextField(
                                value = pumpRoomCode,
                                onValueChange = { pumpRoomCode = it },
                                label = { Text("Pump Room") },
                                placeholder = { Text("#4028") },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f).testTag("commercial_pump_room_input")
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f).testTag("cust_input_phone")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.weight(1f).testTag("cust_input_email")
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Customer Notes & Instructions") },
                        placeholder = { Text("e.g. Leave hose wrapped, knock before entry") },
                        modifier = Modifier.fillMaxWidth().testTag("cust_input_notes")
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gallonsText,
                            onValueChange = { gallonsText = it },
                            label = { Text("Pool Gallons") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("cust_input_gallons")
                        )
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate ($/mo)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("cust_input_rate")
                        )
                    }
                }
                item {
                    // Day Picker
                    ExposedDropdownMenuBox(
                        expanded = dayExpanded,
                        onExpandedChange = { dayExpanded = !dayExpanded }
                    ) {
                        OutlinedTextField(
                            value = day,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Service Route Day") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dayExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_day")
                        )
                        ExposedDropdownMenu(
                            expanded = dayExpanded,
                            onDismissRequest = { dayExpanded = false }
                        ) {
                            days.forEach { d ->
                                DropdownMenuItem(
                                    text = { Text(d) },
                                    onClick = {
                                        day = d
                                        dayExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Pool Type
                    ExposedDropdownMenuBox(
                        expanded = poolTypeExpanded,
                        onExpandedChange = { poolTypeExpanded = !poolTypeExpanded }
                    ) {
                        OutlinedTextField(
                            value = poolType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pool System") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = poolTypeExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = poolTypeExpanded,
                            onDismissRequest = { poolTypeExpanded = false }
                        ) {
                            poolTypes.forEach { pt ->
                                DropdownMenuItem(
                                    text = { Text(pt) },
                                    onClick = {
                                        poolType = pt
                                        poolTypeExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Surface Type
                    ExposedDropdownMenuBox(
                        expanded = surfaceExpanded,
                        onExpandedChange = { surfaceExpanded = !surfaceExpanded }
                    ) {
                        OutlinedTextField(
                            value = surfaceType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pool Surface Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = surfaceExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_surface")
                        )
                        ExposedDropdownMenu(
                            expanded = surfaceExpanded,
                            onDismissRequest = { surfaceExpanded = false }
                        ) {
                            surfaceTypes.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st) },
                                    onClick = {
                                        surfaceType = st
                                        surfaceExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Assigned Technician
                    var techPickerExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = techPickerExpanded,
                        onExpandedChange = { techPickerExpanded = !techPickerExpanded }
                    ) {
                        OutlinedTextField(
                            value = assignedTech,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assigned Field Technician") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = techPickerExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_tech")
                        )
                        ExposedDropdownMenu(
                            expanded = techPickerExpanded,
                            onDismissRequest = { techPickerExpanded = false }
                        ) {
                            technicians.forEach { tech ->
                                DropdownMenuItem(
                                    text = { Text("${tech.name} (${tech.truckNumber})") },
                                    onClick = {
                                        assignedTech = tech.name
                                        techPickerExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    PoolEquipmentSelectorSection(
                        equipmentNotes = equipmentNotes,
                        onEquipmentNotesChange = { equipmentNotes = it },
                        testTagPrefix = "cust_equip"
                    )
                }
                item {
                    OutlinedTextField(
                        value = gateCode,
                        onValueChange = { gateCode = it },
                        label = { Text("Gate Access / Code") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = petWarning,
                        onValueChange = { petWarning = it },
                        label = { Text("Pet Warnings") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val gallons = gallonsText.toIntOrNull() ?: 15000
                    val rate = rateText.toDoubleOrNull() ?: 165.0
                    val cleanAddress = com.example.util.AddressAutocompleteService.sanitizeAddress(address)
                    val addressChanged = customer != null &&
                        !com.example.util.AddressAutocompleteService.sanitizeAddress(customer.address)
                            .equals(cleanAddress, ignoreCase = true)
                    val saveLat = resolvedLat ?: if (addressChanged) 0.0 else (customer?.latitude ?: 0.0)
                    val saveLon = resolvedLon ?: if (addressChanged) 0.0 else (customer?.longitude ?: 0.0)
                    val updated = (customer ?: Customer(
                        id = "cust_${System.currentTimeMillis()}",
                        name = name.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        address = cleanAddress,
                        latitude = saveLat,
                        longitude = saveLon
                    )).copy(
                        name = name.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        address = cleanAddress,
                        latitude = saveLat,
                        longitude = saveLon,
                        notes = notes,
                        poolGallons = gallons,
                        poolType = poolType,
                        surfaceType = surfaceType,
                        equipmentNotes = equipmentNotes,
                        monthlyRate = rate,
                        serviceDayOfWeek = day,
                        assignedTechnician = assignedTech,
                        gateCode = gateCode,
                        petWarning = petWarning,
                        propertyType = propertyType,
                        commercialFacilityName = if (propertyType.equals("COMMERCIAL", ignoreCase = true)) {
                            commercialFacilityName.trim()
                        } else "",
                        pumpRoomCode = if (propertyType.equals("COMMERCIAL", ignoreCase = true)) {
                            pumpRoomCode.trim()
                        } else ""
                    )
                    onSave(updated)
                },
                enabled = name.isNotBlank() && address.isNotBlank(),
                modifier = Modifier.testTag("save_customer_submit_btn")
            ) {
                Text("Save Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerProfileDialog(
    customer: Customer,
    serviceReports: List<ServiceReport>,
    technicians: List<com.example.data.model.Technician>,
    onDismiss: () -> Unit,
    onStartService: () -> Unit,
    onEdit: () -> Unit,
    onOpenPortal: () -> Unit,
    onAssignTechnician: (String) -> Unit,
    onReassignDay: (String) -> Unit,
    onLogWaterChemistry: () -> Unit = {},
    hasAdminAccess: Boolean = true,
    customerInvoices: List<Invoice> = emptyList(),
    customerWorkOrders: List<WorkOrder> = emptyList(),
    bodiesOfWater: List<com.example.data.model.BodyOfWater> = emptyList(),
    onSaveBodyOfWater: (com.example.data.model.BodyOfWater) -> Unit = {},
    onDeleteBodyOfWater: (com.example.data.model.BodyOfWater) -> Unit = {},
    onOpenInvoice: (Invoice) -> Unit = {},
    onOpenWorkOrder: (WorkOrder) -> Unit = {},
    onSendSms: () -> Unit = {},
    dayCustomers: List<Customer> = listOf(customer),
    chemicalInventory: List<com.example.data.model.ChemicalEntity> = emptyList(),
    onUpdateMonthlyRate: ((Double) -> Unit)? = null,
    financialConfig: com.example.util.ExecutiveFinancialConfig = com.example.util.ExecutiveFinancialConfig(),
    onSaveServiceFrequency: ((com.example.util.ServiceFrequency) -> Unit)? = null,
    customerEquipment: List<com.example.data.model.PoolEquipment> = emptyList(),
    currentTechnicianName: String = "",
    onSaveEquipment: (com.example.data.model.PoolEquipment) -> Unit = {},
    onDeleteEquipment: (com.example.data.model.PoolEquipment) -> Unit = {},
    onScanEquipmentDataPlate: (suspend (android.graphics.Bitmap) -> Result<com.example.util.EquipmentDataPlateScanResult>)? = null,
    onCreateWorkOrderForEquipment: ((com.example.data.model.PoolEquipment, String) -> Unit)? = null,
    onBuildEstimateForEquipment: ((com.example.data.model.PoolEquipment) -> Unit)? = null
) {
    val context = LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val vTheme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons, isDark, themeMode) {
        getCustomerVisualTheme(customer, isDark, themeMode)
    }
    val initials = getCustomerInitials(customer.name)
    var techDropdownExpanded by remember { mutableStateOf(false) }
    var dayDropdownExpanded by remember { mutableStateOf(false) }
    val daysOfWeek = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val dateFormat = remember { customerProfileDateFormat.get() ?: SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }

    val sortedReports = remember(serviceReports) {
        serviceReports.sortedByDescending { it.serviceTimestamp }
    }
    val latestReport = sortedReports.firstOrNull()
    val lsiSnapshot = remember(latestReport) {
        com.example.ui.components.computePoolLsiSnapshot(latestReport)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, vTheme.borderColor.copy(alpha = 0.85f)),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("customer_profile_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Signature Jewel-Toned Aquatic Hero Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(vTheme.gradient)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(2.dp, Color.White.copy(alpha = 0.9f)),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customer.name,
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${customer.serviceDayOfWeek} Route • Stop #${customer.stopOrder} • ${customer.assignedTechnician.ifBlank { "Robert Offenbacker" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE0F2FE),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasAdminAccess) {
                                Surface(
                                    color = Color(0xFFF5BD02),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("profile_rate_badge")
                                ) {
                                    val formattedRateBadge = if (customer.monthlyRate % 1.0 == 0.0) {
                                        "$${customer.monthlyRate.toInt()}/mo"
                                    } else {
                                        "$${"%.2f".format(Locale.US, customer.monthlyRate)}/mo"
                                    }
                                    Text(
                                        text = formattedRateBadge,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF0B2562),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProfileHeroChip(
                                icon = vTheme.poolIcon,
                                text = "${vTheme.poolTypeLabel} • %,d gal".format(customer.poolGallons)
                            )
                            ProfileHeroChip(
                                icon = Icons.Default.Waves,
                                text = "${customer.surfaceType} Surface"
                            )
                            ProfileHeroChip(
                                icon = Icons.Default.CheckCircle,
                                text = if (sortedReports.isNotEmpty()) "${sortedReports.size} Visits Logged" else "New Pool Account"
                            )
                            if (customer.propertyType.equals("COMMERCIAL", ignoreCase = true)) {
                                ProfileHeroChip(
                                    icon = Icons.Default.Pool,
                                    text = buildString {
                                        append("Commercial")
                                        if (customer.pumpRoomCode.isNotBlank()) {
                                            append(" • Pump Room ${customer.pumpRoomCode}")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Scrollable Content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("profile_lazy_column"),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1-Tap Quick Action Dock (Balanced 2-Row Layout)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onStartService,
                                    colors = ButtonDefaults.buttonColors(containerColor = vTheme.primaryColor),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(if (hasAdminAccess) 1.3f else 1f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Service Pool", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                if (hasAdminAccess) {
                                    FilledTonalButton(
                                        onClick = onEdit,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .testTag("profile_edit_btn"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Edit Account", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        com.example.util.IntentSafety.safeDialPhone(context, customer.phone)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Call", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onSendSms,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("profile_text_customer_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Text", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                if (hasAdminAccess) {
                                    OutlinedButton(
                                        onClick = onOpenPortal,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Portal", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    // Commercial Multi-Body of Water Management Section
                    if (customer.propertyType.equals("COMMERCIAL", ignoreCase = true) || bodiesOfWater.isNotEmpty()) {
                        item(key = "profile_commercial_bodies") {
                            com.example.ui.components.BodiesOfWaterManagerSection(
                                customer = customer,
                                bodiesOfWater = bodiesOfWater,
                                hasAdminAccess = hasAdminAccess,
                                onSaveBody = onSaveBodyOfWater,
                                onDeleteBody = onDeleteBodyOfWater
                            )
                        }
                    }

                    // Intelligent Customer Profitability Analyzer (Admin Financial Intelligence)
                    if (hasAdminAccess) {
                        item(key = "profile_profitability_analyzer") {
                            com.example.ui.components.CustomerProfitabilityCard(
                                customer = customer,
                                dayCustomers = dayCustomers,
                                serviceReports = sortedReports,
                                chemicalInventory = chemicalInventory,
                                technicians = technicians,
                                hasAdminAccess = hasAdminAccess,
                                financialConfig = financialConfig,
                                onApplyMonthlyRate = onUpdateMonthlyRate,
                                onSaveServiceFrequency = onSaveServiceFrequency
                            )
                        }
                    }

                    // Dedicated Location & Equipment Reference Photos (Separate from weekly service report photos)
                    item(key = "profile_location_equipment_photos") {
                        com.example.ui.components.CustomerSitePhotoGalleryCard(
                            customer = customer,
                            equipmentList = customerEquipment,
                            currentTechnicianName = currentTechnicianName,
                            onSaveEquipment = onSaveEquipment
                        )
                    }

                    // Digital Pool Equipment Profile (Field Technicians & Admins)
                    item(key = "profile_digital_equipment") {
                        com.example.ui.components.CustomerEquipmentProfilesSection(
                            customer = customer,
                            equipmentList = customerEquipment,
                            currentTechnicianName = currentTechnicianName,
                            hasAdminAccess = hasAdminAccess,
                            linkedWorkOrders = customerWorkOrders,
                            onCreateWorkOrderForEquipment = onCreateWorkOrderForEquipment,
                            onBuildEstimateForEquipment = onBuildEstimateForEquipment,
                            onSaveEquipment = onSaveEquipment,
                            onDeleteEquipment = onDeleteEquipment,
                            onScanDataPlate = { bitmap ->
                                onScanEquipmentDataPlate?.invoke(bitmap)
                                    ?: Result.failure(IllegalStateException("AI scanner unavailable in this context."))
                            }
                        )
                    }

                    // Water Health & Live LSI Snapshot Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = vTheme.cardTint),
                            border = BorderStroke(1.dp, vTheme.primaryColor.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("profile_water_health_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Water Balance & LSI Health",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (lsiSnapshot != null) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = lsiSnapshot.statusColor.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, lsiSnapshot.statusColor.copy(alpha = 0.6f))
                                        ) {
                                            Text(
                                                text = "LSI %+.2f • %s".format(Locale.US, lsiSnapshot.lsi, lsiSnapshot.statusLabel),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = lsiSnapshot.statusColor,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "No chemistry logged yet",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (latestReport != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ProfileChemMetricBox(
                                            label = "Free Cl",
                                            value = "${latestReport.freeChlorine} ppm",
                                            modifier = Modifier.weight(1f)
                                        )
                                        ProfileChemMetricBox(
                                            label = "pH",
                                            value = "${latestReport.pH}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        ProfileChemMetricBox(
                                            label = "Alkalinity",
                                            value = "${latestReport.totalAlkalinity}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        ProfileChemMetricBox(
                                            label = "Filter PSI",
                                            value = "${latestReport.filterPressurePsi} PSI",
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    com.example.ui.components.CustomerChemistrySparkline(reports = sortedReports)
                                }
                            }
                        }
                    }

                    // Gate Code & Safety Vault Card (Dark-Theme Native)
                    item {
                        val hasGate = customer.gateCode.isNotBlank()
                        val gateBg = when {
                            hasGate && isDark -> Color(0xFF422006).copy(alpha = 0.72f)
                            hasGate -> Color(0xFFFFF8E1)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        }
                        val gateBorder = if (hasGate) Color(0xFFF59E0B).copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                        val gateTitleColor = if (hasGate) {
                            if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
                        } else MaterialTheme.colorScheme.onSurface

                        Card(
                            colors = CardDefaults.cardColors(containerColor = gateBg),
                            border = BorderStroke(1.dp, gateBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_safety_vault_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        tint = if (hasGate) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Gate & Backyard Safety Vault",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = gateTitleColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (hasGate) Color(0xFFF59E0B).copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasGate) Color(0xFFF59E0B).copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("profile_gate_code_badge")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (hasGate) Icons.Default.Lock else Icons.Default.LockOpen,
                                            contentDescription = null,
                                            tint = gateTitleColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (hasGate) "CODE: ${customer.gateCode}" else "OPEN LATCH",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Black,
                                            color = gateTitleColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                if (customer.petWarning.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val petBg = if (isDark) Color(0xFF4C0519).copy(alpha = 0.7f) else Color(0xFFFFE4E6)
                                    val petText = if (isDark) Color(0xFFFDA4AF) else Color(0xFFBE123C)
                                    Surface(
                                        color = petBg,
                                        border = BorderStroke(1.dp, petText.copy(alpha = 0.45f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Pets, contentDescription = null, tint = petText, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Pet Alert: ${customer.petWarning}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = petText,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Service Address & Navigation
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Service Location & Direct Contact",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = customer.address,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${customer.phone.ifBlank { "No phone" }} • ${customer.email.ifBlank { "No email" }}",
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
                                            val navDest = customer.address.trim().ifBlank { "${customer.latitude},${customer.longitude}" }
                                            val encodedDest = Uri.encode(navDest)
                                            val uri = Uri.parse("google.navigation:q=$encodedDest")
                                            val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                                                setPackage("com.google.android.apps.maps")
                                            }
                                            try {
                                                context.startActivity(mapIntent)
                                            } catch (_: Exception) {
                                                try {
                                                    val fallback = Uri.parse("geo:0,0?q=$encodedDest")
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, fallback))
                                                } catch (_: Exception) {
                                                    try {
                                                        val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encodedDest")
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            "Google Maps",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (customer.email.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                com.example.util.IntentSafety.safeSendEmail(context, customer.email)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "Email Client",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Pool Specifications & System
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Pool Equipment & Hydraulic Specs",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Pool Volume:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${"%,d".format(customer.poolGallons)} Gallons", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Sanitation System:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(customer.poolType, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Interior Surface:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(customer.surfaceType, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = customer.equipmentNotes.ifBlank { "Standard variable-speed pump and cartridge filter" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (customer.notes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Field Directive: ${customer.notes}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Assigned Route & Technician Management (Admin only)
                    if (hasAdminAccess) {
                        item {
                            val currentAssignedTech = customer.assignedTechnician.ifBlank { "Robert Offenbacker" }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("profile_admin_assignment_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Technician & Route Dispatch",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.ExtraBold
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Assigned Tech",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = currentAssignedTech,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Box {
                                            FilledTonalButton(
                                                onClick = { techDropdownExpanded = true },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .widthIn(min = 132.dp)
                                                    .height(44.dp)
                                                    .testTag("profile_reassign_tech_btn")
                                            ) {
                                                Text(
                                                    text = "Reassign",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "Select technician",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = techDropdownExpanded,
                                                onDismissRequest = { techDropdownExpanded = false },
                                                modifier = Modifier.widthIn(min = 240.dp)
                                            ) {
                                                technicians.forEach { tech ->
                                                    val isSelected = tech.name.equals(currentAssignedTech, ignoreCase = true)
                                                    DropdownMenuItem(
                                                        text = {
                                                            Column {
                                                                Text(
                                                                    text = tech.name,
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                                )
                                                                if (tech.truckNumber.isNotBlank()) {
                                                                    Text(
                                                                        text = tech.truckNumber,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                            }
                                                        },
                                                        trailingIcon = if (isSelected) {
                                                            {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        } else null,
                                                        onClick = {
                                                            onAssignTechnician(tech.name)
                                                            techDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Route Day",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${customer.serviceDayOfWeek} (Stop #${customer.stopOrder})",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Box {
                                            OutlinedButton(
                                                onClick = { dayDropdownExpanded = true },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .widthIn(min = 132.dp)
                                                    .height(44.dp)
                                                    .testTag("profile_change_day_btn")
                                            ) {
                                                Text(
                                                    text = "Change Day",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "Select route day",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = dayDropdownExpanded,
                                                onDismissRequest = { dayDropdownExpanded = false },
                                                modifier = Modifier.widthIn(min = 200.dp)
                                            ) {
                                                daysOfWeek.forEach { day ->
                                                    val isCurrentDay = day.equals(customer.serviceDayOfWeek, ignoreCase = true)
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = day,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = if (isCurrentDay) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (isCurrentDay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        },
                                                        trailingIcon = if (isCurrentDay) {
                                                            {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        } else null,
                                                        onClick = {
                                                            onReassignDay(day)
                                                            dayDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Linked Billing & Active Invoices Hub
                    item {
                        val pendingInvoices = remember(customerInvoices) {
                            customerInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }
                        }
                        val pendingAmount = remember(pendingInvoices) {
                            pendingInvoices.sumOf { it.amount }
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("profile_invoices_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Paid, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Linked Billing & Invoices (${customerInvoices.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    if (pendingAmount > 0) {
                                        Surface(
                                            color = Color(0xFFEF4444).copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = "$%,.2f Due".format(pendingAmount),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (customerInvoices.isNotEmpty()) {
                                        Surface(
                                            color = Color(0xFF10B981).copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "All Paid ✓",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF059669),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (customerInvoices.isEmpty()) {
                                    Text(
                                        text = "No invoices generated yet for this client.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    customerInvoices.take(3).forEach { inv ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                            modifier = Modifier.fillMaxWidth().clickable { onOpenInvoice(inv) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(inv.invoiceNumber, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                    Text(inv.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text("$%,.2f".format(inv.amount), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                                    val isPaid = inv.status.equals("PAID", ignoreCase = true)
                                                    Text(
                                                        text = inv.status.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isPaid) Color(0xFF059669) else Color(0xFFEA580C),
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Linked Repairs & Work Orders Hub
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("profile_work_orders_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Assignment, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Work Orders & Repairs (${customerWorkOrders.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    val urgentCount = customerWorkOrders.count { it.priority.equals("Urgent", ignoreCase = true) || it.category.contains("Emergency", ignoreCase = true) }
                                    if (urgentCount > 0) {
                                        Surface(
                                            color = Color(0xFFEF4444).copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f))
                                        ) {
                                            Text(
                                                text = "🚨 $urgentCount Urgent",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (customerWorkOrders.isEmpty()) {
                                    Text(
                                        text = "No open or scheduled repairs for this client.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    customerWorkOrders.take(3).forEach { wo ->
                                        val isUrgent = wo.priority.equals("Urgent", ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isUrgent) Color(0xFFEF4444).copy(alpha = 0.5f)
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                            ),
                                            modifier = Modifier.fillMaxWidth().clickable { onOpenWorkOrder(wo) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = wo.category,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        if (isUrgent) {
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(
                                                                text = "URGENT",
                                                                color = Color(0xFFDC2626),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Black,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "Assigned: ${wo.assignedTechnician} • ${if (wo.scheduledDate.isNotBlank()) wo.scheduledDate else "Unscheduled"}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = when (wo.status.uppercase()) {
                                                        "COMPLETED" -> Color(0xFF10B981).copy(alpha = 0.15f)
                                                        "IN_PROGRESS" -> Color(0xFF0284C7).copy(alpha = 0.15f)
                                                        else -> Color(0xFFF59E0B).copy(alpha = 0.15f)
                                                    }
                                                ) {
                                                    Text(
                                                        text = wo.status,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when (wo.status.uppercase()) {
                                                            "COMPLETED" -> Color(0xFF059669)
                                                            "IN_PROGRESS" -> Color(0xFF0284C7)
                                                            else -> Color(0xFFD97706)
                                                        },
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recent Service Visit History
                    item {
                        Text(
                            text = "Recent Service Reports (${sortedReports.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (sortedReports.isEmpty()) {
                        item {
                            Text(
                                text = "No service visits recorded yet for this pool account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(sortedReports.take(5), key = { it.id }) { report ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = dateFormat.format(Date(report.serviceTimestamp)),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = report.technicianName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Cl: ${report.freeChlorine} ppm • pH: ${report.pH} • Alk: ${report.totalAlkalinity} ppm • Filter: ${report.filterPressurePsi} PSI",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (report.technicianNotes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = report.technicianNotes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Pinned Bottom Action Bar
                Surface(
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = onStartService,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("dialog_service_pool_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Service Pool", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeroChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ProfileChemMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
