package com.example.util

import com.example.data.model.Customer
import com.example.data.model.Invoice
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MonthlyBillingPreview(
    val monthLabel: String,
    val year: Int,
    val monthZeroBased: Int,
    val billingDateMillis: Long,
    val customersDue: List<Customer>,
    val alreadyBilledCount: Int,
    val inactiveOrZeroRateCount: Int
) {
    val totalAmount: Double
        get() = customersDue.sumOf { it.monthlyRate }
}

data class MonthlyBillingResult(
    val monthLabel: String,
    val createdInvoices: List<Invoice>,
    val skippedAlreadyBilledCount: Int,
    val duplicatesRemovedCount: Int = 0
)

/**
 * Enforces strict once-per-calendar-month billing anchored to the 1st of the month.
 * Customers are never billed per completed visit; monthly billing runs once per calendar month
 * with deterministic monthly IDs and deduplicates any redundant monthly or exact-copy invoices.
 */
object MonthlyBillingPlanner {

    private val monthNamesLower = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december"
    )

    fun formatMonthLabel(nowMillis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("MMMM yyyy", Locale.US).format(Date(nowMillis))
    }

    fun formatMonthTag(year: Int, monthZeroBased: Int): String {
        return "%04d-%02d".format(Locale.US, year, monthZeroBased + 1)
    }

    /**
     * Returns 08:00 AM local time on the 1st day of the target calendar month.
     */
    fun firstOfMonthMillis(year: Int, monthZeroBased: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun firstOfCurrentMonthMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return firstOfMonthMillis(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun sanitizeIdPart(raw: String, fallback: String = "cust"): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return if (cleaned.isNotBlank()) cleaned else fallback
    }

    /**
     * Deterministic document/row ID so concurrent phone & web runs merge into one document
     * instead of creating duplicate monthly invoices for the same customer and calendar month.
     */
    fun canonicalMonthlyInvoiceId(
        customerId: String,
        year: Int,
        monthZeroBased: Int
    ): String {
        val safeCust = sanitizeIdPart(customerId, "cust")
        return "inv_monthly_${safeCust}_${year}_${"%02d".format(Locale.US, monthZeroBased + 1)}"
    }

    fun canonicalMonthlyInvoiceNumber(
        customerId: String,
        year: Int,
        monthZeroBased: Int
    ): String {
        val ym = "%04d%02d".format(Locale.US, year, monthZeroBased + 1)
        val suffix = ((customerId.hashCode().toLong() and 0x7FFFFFFFL) % 9000L + 1000L).toInt()
        return "INV-$ym-$suffix"
    }

    fun isMonthlyServiceInvoice(invoice: Invoice): Boolean {
        if (invoice.id.startsWith("inv_monthly_")) return true
        val desc = invoice.description.lowercase(Locale.US).trim().replace(Regex("\\s+"), " ")
        return desc.startsWith("monthly pool service") ||
            desc.startsWith("monthly service") ||
            desc.startsWith("monthly pool maintenance") ||
            desc.startsWith("regular pool maintenance") ||
            desc.startsWith("recurring pool service") ||
            desc.contains("monthly pool service —") ||
            desc.contains("monthly pool service -") ||
            desc.contains("regular pool maintenance") ||
            desc.contains("recurring pool service")
    }

    private fun extractLabeledMonthYear(invoice: Invoice): Pair<Int, Int>? {
        val idMatch = Regex("^inv_monthly_.*_(\\d{4})_(\\d{2})$").find(invoice.id)
        if (idMatch != null) {
            val y = idMatch.groupValues[1].toIntOrNull()
            val m = idMatch.groupValues[2].toIntOrNull()?.minus(1)
            if (y != null && m != null && m in 0..11) return y to m
        }
        val desc = invoice.description.lowercase(Locale.US)
        for (mIdx in monthNamesLower.indices) {
            val match = Regex("\\b${monthNamesLower[mIdx]}\\s+(20\\d{2})\\b").find(desc)
            if (match != null) {
                val y = match.groupValues[1].toIntOrNull()
                if (y != null) return y to mIdx
            }
        }
        return null
    }

    fun invoiceBillingYearMonth(invoice: Invoice): Pair<Int, Int> {
        extractLabeledMonthYear(invoice)?.let { return it }
        val cal = Calendar.getInstance().apply { timeInMillis = invoice.issueDate }
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun isMonthlyServiceInvoiceForMonth(
        invoice: Invoice,
        year: Int,
        monthZeroBased: Int,
        monthLabel: String
    ): Boolean {
        if (!isMonthlyServiceInvoice(invoice)) return false
        val desc = invoice.description.lowercase(Locale.US)
        if (desc.contains(monthLabel.lowercase(Locale.US))) {
            return true
        }
        val (invYear, invMonth) = invoiceBillingYearMonth(invoice)
        return invYear == year && invMonth == monthZeroBased
    }

    private fun canonicalCustomerKey(
        customerId: String,
        customerName: String,
        customerEmail: String,
        customersById: Map<String, Customer>,
        customersByName: Map<String, Customer>,
        customersByEmail: Map<String, Customer>
    ): String {
        val rawId = customerId.trim()
        val matchedCustomer = customersById[rawId]
            ?: customersById[sanitizeIdPart(rawId)]
            ?: customerEmail.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { customersByEmail[it] }
            ?: customerName.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { customersByName[it] }
        if (matchedCustomer != null) {
            return "id:${matchedCustomer.id.trim()}"
        }
        if (rawId.isNotBlank()) return "id:$rawId"
        val cleanName = customerName.trim().lowercase(Locale.US)
        if (cleanName.isNotBlank()) return "name:$cleanName"
        val cleanEmail = customerEmail.trim().lowercase(Locale.US)
        return if (cleanEmail.isNotBlank()) "email:$cleanEmail" else "unknown"
    }

    private fun invoiceWinnerPriority(invoice: Invoice): Long {
        val statusWeight = when (invoice.status.uppercase(Locale.US)) {
            "PAID" -> 3_000_000_000_000L
            "OVERDUE" -> 2_000_000_000_000L
            else -> 1_000_000_000_000L
        }
        val paidBonus = if ((invoice.paidDate ?: 0L) > 0L) 500_000_000_000L else 0L
        val canonicalIdBonus = if (invoice.id.startsWith("inv_monthly_")) 100_000_000_000L else 0L
        val recencyScore = (invoice.lastModified / 1000L).coerceIn(0L, 99_999_999_999L)
        return statusWeight + paidBonus + canonicalIdBonus + recencyScore
    }

    /**
     * Identifies redundant duplicate invoices that should be removed while keeping one canonical
     * record per group:
     * 1) Multiple monthly recurring service invoices for the same customer in the same month.
     * 2) Exact duplicate copies (same customer, month, amount in cents, and normalized description).
     */
    fun findDuplicateInvoices(
        invoices: List<Invoice>,
        customers: List<Customer> = emptyList()
    ): List<Invoice> {
        if (invoices.size <= 1) return emptyList()

        val customersById = mutableMapOf<String, Customer>()
        val customersByName = mutableMapOf<String, Customer>()
        val customersByEmail = mutableMapOf<String, Customer>()
        customers.forEach { c ->
            customersById[c.id.trim()] = c
            customersById[sanitizeIdPart(c.id)] = c
            c.name.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { customersByName.putIfAbsent(it, c) }
            c.email.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { customersByEmail.putIfAbsent(it, c) }
        }

        val duplicatesToRemove = LinkedHashMap<String, Invoice>()

        // Pass 1: At most one monthly recurring invoice per identified customer per calendar month
        val monthlyGroups = invoices
            .asSequence()
            .filter { isMonthlyServiceInvoice(it) }
            .mapNotNull { inv ->
                val custKey = canonicalCustomerKey(
                    inv.customerId,
                    inv.customerName,
                    inv.customerEmail,
                    customersById,
                    customersByName,
                    customersByEmail
                )
                if (custKey == "unknown") null
                else {
                    val (y, m) = invoiceBillingYearMonth(inv)
                    "monthly|$custKey|${formatMonthTag(y, m)}" to inv
                }
            }
            .groupBy({ it.first }, { it.second })

        monthlyGroups.values.forEach { group ->
            if (group.size > 1) {
                val sorted = group.sortedWith(
                    compareByDescending<Invoice> { invoiceWinnerPriority(it) }
                        .thenBy { it.issueDate }
                        .thenBy { it.id }
                )
                sorted.drop(1).forEach { dup ->
                    duplicatesToRemove[dup.id] = dup
                }
            }
        }

        // Pass 2: Exact duplicate copies among remaining invoices (identified customer, same month, amount, description)
        val remaining = invoices.filter { it.id !in duplicatesToRemove }
        val exactGroups = remaining
            .mapNotNull { inv ->
                val custKey = canonicalCustomerKey(
                    inv.customerId,
                    inv.customerName,
                    inv.customerEmail,
                    customersById,
                    customersByName,
                    customersByEmail
                )
                if (custKey == "unknown") null
                else {
                    val cal = Calendar.getInstance().apply { timeInMillis = inv.issueDate }
                    val ym = formatMonthTag(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
                    val cents = Math.round(inv.amount * 100.0)
                    val normDesc = inv.description.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
                    "exact|$custKey|$ym|$cents|$normDesc" to inv
                }
            }
            .groupBy({ it.first }, { it.second })

        exactGroups.values.forEach { group ->
            if (group.size > 1) {
                val sorted = group.sortedWith(
                    compareByDescending<Invoice> { invoiceWinnerPriority(it) }
                        .thenBy { it.issueDate }
                        .thenBy { it.id }
                )
                sorted.drop(1).forEach { dup ->
                    duplicatesToRemove[dup.id] = dup
                }
            }
        }

        return duplicatesToRemove.values.toList()
    }

    fun buildPreview(
        customers: List<Customer>,
        invoices: List<Invoice>,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyBillingPreview {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val monthZeroBased = cal.get(Calendar.MONTH)
        val monthLabel = formatMonthLabel(nowMillis)
        val billingDateMillis = firstOfMonthMillis(year, monthZeroBased)

        val eligible = customers.filter { it.isActive && it.monthlyRate > 0.0 }
        val ineligibleCount = customers.size - eligible.size

        val monthInvoices = invoices.filter {
            isMonthlyServiceInvoiceForMonth(it, year, monthZeroBased, monthLabel)
        }
        val billedCustomerIds = mutableSetOf<String>()
        val billedNames = mutableSetOf<String>()
        val billedEmails = mutableSetOf<String>()
        monthInvoices.forEach { inv ->
            inv.customerId.trim().takeIf { it.isNotBlank() }?.let {
                billedCustomerIds += it
                billedCustomerIds += sanitizeIdPart(it)
            }
            inv.customerName.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { billedNames += it }
            inv.customerEmail.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { billedEmails += it }
        }

        val due = eligible.filter { customer ->
            val idHit = customer.id.trim() in billedCustomerIds || sanitizeIdPart(customer.id) in billedCustomerIds
            val nameHit = customer.name.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { it in billedNames } == true
            val emailHit = customer.email.trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { it in billedEmails } == true
            !idHit && !nameHit && !emailHit
        }
        val skipped = eligible.size - due.size

        return MonthlyBillingPreview(
            monthLabel = monthLabel,
            year = year,
            monthZeroBased = monthZeroBased,
            billingDateMillis = billingDateMillis,
            customersDue = due,
            alreadyBilledCount = skipped,
            inactiveOrZeroRateCount = ineligibleCount
        )
    }
}
