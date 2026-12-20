package com.example.util

import com.example.data.model.Customer
import com.example.data.model.EquipmentCategory
import com.example.data.model.PoolEquipment
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Equipment photograph entry stored in a PoolEquipment profile for visual service history.
 */
data class EquipmentPhotoEntry(
    val uri: String,
    val caption: String = "Equipment photo",
    val takenAtMillis: Long = System.currentTimeMillis(),
    val isDataPlate: Boolean = false
)

enum class SitePhotoCategory(val label: String, val isLocationGroup: Boolean) {
    LOCATION_ACCESS("Location / Access", true),
    GATE_ENTRY("Gate / Entry", true),
    SITE_OVERVIEW("Site Overview", true),
    EQUIPMENT_PAD("Equipment Pad", false),
    PUMP_FILTER("Pump / Filter", false),
    CHEMICAL_UTILITY("Chemical / Utility", false);

    companion object {
        fun fromString(raw: String?): SitePhotoCategory {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.name.equals(clean, ignoreCase = true) ||
                    it.label.equals(clean, ignoreCase = true)
            } ?: EQUIPMENT_PAD
        }
    }
}

/**
 * Permanent customer location or equipment reference photograph (strictly separate from weekly service photos).
 */
data class CustomerSitePhoto(
    val id: String = "sph_${System.currentTimeMillis()}",
    val uri: String,
    val thumbDataUrl: String = "",
    val category: SitePhotoCategory = SitePhotoCategory.EQUIPMENT_PAD,
    val caption: String = "",
    val takenAtMillis: Long = System.currentTimeMillis(),
    val uploadedBy: String = ""
) {
    val displaySource: String
        get() = uri.ifBlank { thumbDataUrl }
}

/**
 * Replacement part catalog entry stored on a PoolEquipment profile for repair preparation.
 */
data class EquipmentReplacementPart(
    val partName: String,
    val partNumber: String = "",
    val quantity: Int = 1,
    val notes: String = ""
)

/**
 * Preventive maintenance log entry attached to a PoolEquipment profile.
 */
data class EquipmentMaintenanceLog(
    val id: String = "mnt_${System.currentTimeMillis()}",
    val dateMillis: Long = System.currentTimeMillis(),
    val technicianName: String = "",
    val taskSummary: String,
    val nextDueDateMillis: Long? = null,
    val notes: String = ""
)

enum class WarrantyStatusLevel(val label: String) {
    ACTIVE("Warranty Active"),
    EXPIRING_SOON("Expiring Soon"),
    EXPIRED("Warranty Expired"),
    UNKNOWN("No Warranty Set")
}

data class WarrantyEvaluation(
    val level: WarrantyStatusLevel,
    val daysRemaining: Long?,
    val statusLabel: String,
    val reminderMessage: String?
)

data class EquipmentAgeSummary(
    val years: Int,
    val months: Int,
    val formattedAge: String,
    val isAgingAsset: Boolean
)

enum class EquipmentReminderType(val label: String) {
    WARRANTY_EXPIRED("Warranty Expired"),
    WARRANTY_EXPIRING_SOON("Warranty Reminder"),
    MAINTENANCE_OVERDUE("Maintenance Overdue"),
    MAINTENANCE_DUE_SOON("Maintenance Due Soon")
}

data class EquipmentReminderAlert(
    val equipmentId: String,
    val customerId: String,
    val customerName: String,
    val equipmentTitle: String,
    val type: EquipmentReminderType,
    val message: String,
    val daysDelta: Long,
    val isUrgent: Boolean
)

data class PortfolioEquipmentIntelligence(
    val totalEquipmentCount: Int,
    val customersWithEquipmentCount: Int,
    val aiScannedCount: Int,
    val activeWarrantiesCount: Int,
    val expiringSoonWarrantiesCount: Int,
    val expiredWarrantiesCount: Int,
    val maintenanceRemindersCount: Int,
    val topManufacturers: List<Pair<String, Int>>,
    val urgentReminders: List<EquipmentReminderAlert>
)

/**
 * Deterministic intelligence engine for Digital Pool Equipment Profiles:
 * - Equipment age calculation from installation date
 * - Automatic warranty expiration tracking and reminder alerts (<= 90 days)
 * - Preventive maintenance scheduling and due-soon reminders (<= 30 days)
 * - JSON serialization for visual photo history, replacement parts, and maintenance logs
 * - Fleet-wide equipment intelligence summary
 */
object EquipmentProfileEngine {

    private const val MILLIS_PER_DAY = 86_400_000L
    const val WARRANTY_REMINDER_WINDOW_DAYS = 90L
    const val MAINTENANCE_REMINDER_WINDOW_DAYS = 30L
    const val AGING_ASSET_THRESHOLD_YEARS = 7

    fun formatDisplayTitle(equipment: PoolEquipment): String {
        val brandModel = listOf(equipment.manufacturer.trim(), equipment.modelNumber.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return if (brandModel.isNotEmpty()) {
            "${equipment.category}: $brandModel"
        } else {
            equipment.category.ifBlank { "Pool Equipment" }
        }
    }

    fun calculateEquipmentAge(
        installDateMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): EquipmentAgeSummary? {
        if (installDateMillis == null || installDateMillis <= 0L || installDateMillis > nowMillis) {
            return null
        }
        val startCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = installDateMillis }
        val endCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMillis }

        var years = endCal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)
        var months = endCal.get(Calendar.MONTH) - startCal.get(Calendar.MONTH)
        if (endCal.get(Calendar.DAY_OF_MONTH) < startCal.get(Calendar.DAY_OF_MONTH)) {
            months -= 1
        }
        if (months < 0) {
            years -= 1
            months += 12
        }
        years = years.coerceAtLeast(0)
        months = months.coerceIn(0, 11)

        val formatted = when {
            years == 0 && months == 0 -> "< 1 mo old"
            years == 0 -> "$months mo${if (months == 1) "" else "s"} old"
            months == 0 -> "$years yr${if (years == 1) "" else "s"} old"
            else -> "${years}y ${months}m old"
        }
        return EquipmentAgeSummary(
            years = years,
            months = months,
            formattedAge = formatted,
            isAgingAsset = years >= AGING_ASSET_THRESHOLD_YEARS
        )
    }

    fun evaluateWarrantyStatus(
        warrantyExpirationMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): WarrantyEvaluation {
        if (warrantyExpirationMillis == null || warrantyExpirationMillis <= 0L) {
            return WarrantyEvaluation(
                level = WarrantyStatusLevel.UNKNOWN,
                daysRemaining = null,
                statusLabel = "No warranty date",
                reminderMessage = null
            )
        }
        val diffMillis = warrantyExpirationMillis - nowMillis
        val days = diffMillis / MILLIS_PER_DAY
        val formattedDate = formatShortDate(warrantyExpirationMillis)

        return when {
            diffMillis < 0L -> {
                val overdueDays = abs(days).coerceAtLeast(1L)
                WarrantyEvaluation(
                    level = WarrantyStatusLevel.EXPIRED,
                    daysRemaining = -overdueDays,
                    statusLabel = "Expired ($formattedDate)",
                    reminderMessage = "Warranty expired ${overdueDays}d ago on $formattedDate"
                )
            }
            days <= WARRANTY_REMINDER_WINDOW_DAYS -> {
                WarrantyEvaluation(
                    level = WarrantyStatusLevel.EXPIRING_SOON,
                    daysRemaining = days,
                    statusLabel = if (days == 0L) "Expires today" else "Expires in ${days}d",
                    reminderMessage = if (days == 0L) {
                        "Warranty expires today ($formattedDate) — schedule final warranty inspection"
                    } else {
                        "Warranty expires in ${days}d ($formattedDate) — inspect before coverage ends"
                    }
                )
            }
            else -> {
                val yearsLeft = days / 365L
                val label = if (yearsLeft >= 1L) {
                    "Active (${yearsLeft}y+ left)"
                } else {
                    "Active (${days}d left)"
                }
                WarrantyEvaluation(
                    level = WarrantyStatusLevel.ACTIVE,
                    daysRemaining = days,
                    statusLabel = label,
                    reminderMessage = null
                )
            }
        }
    }

    fun evaluateRemindersForEquipment(
        equipmentList: List<PoolEquipment>,
        customerNamesById: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<EquipmentReminderAlert> {
        val alerts = mutableListOf<EquipmentReminderAlert>()
        for (eq in equipmentList) {
            if (EquipmentCategory.isSitePhotoRecord(eq)) continue
            val custName = customerNamesById[eq.customerId].orEmpty().ifBlank { "Account" }
            val title = formatDisplayTitle(eq)

            val warranty = evaluateWarrantyStatus(eq.warrantyExpirationMillis, nowMillis)
            when (warranty.level) {
                WarrantyStatusLevel.EXPIRING_SOON -> {
                    alerts.add(
                        EquipmentReminderAlert(
                            equipmentId = eq.id,
                            customerId = eq.customerId,
                            customerName = custName,
                            equipmentTitle = title,
                            type = EquipmentReminderType.WARRANTY_EXPIRING_SOON,
                            message = warranty.reminderMessage ?: "Warranty expiring soon",
                            daysDelta = warranty.daysRemaining ?: 0L,
                            isUrgent = (warranty.daysRemaining ?: 90L) <= 30L
                        )
                    )
                }
                WarrantyStatusLevel.EXPIRED -> {
                    // Surface recently expired warranties (within past 180 days) so technicians/admins can follow up
                    val daysAgo = abs(warranty.daysRemaining ?: 0L)
                    if (daysAgo <= 180L) {
                        alerts.add(
                            EquipmentReminderAlert(
                                equipmentId = eq.id,
                                customerId = eq.customerId,
                                customerName = custName,
                                equipmentTitle = title,
                                type = EquipmentReminderType.WARRANTY_EXPIRED,
                                message = warranty.reminderMessage ?: "Warranty expired",
                                daysDelta = -(daysAgo),
                                isUrgent = false
                            )
                        )
                    }
                }
                else -> Unit
            }

            // Check latest preventive maintenance log for upcoming or overdue nextDueDateMillis
            val latestLogWithDue = parseMaintenanceHistory(eq.maintenanceHistoryJson)
                .filter { (it.nextDueDateMillis ?: 0L) > 0L }
                .maxByOrNull { it.dateMillis }
            val nextDue = latestLogWithDue?.nextDueDateMillis
            if (nextDue != null && nextDue > 0L) {
                val diffMillis = nextDue - nowMillis
                val days = diffMillis / MILLIS_PER_DAY
                val dueDateStr = formatShortDate(nextDue)
                if (diffMillis < 0L) {
                    val overdue = abs(days).coerceAtLeast(1L)
                    alerts.add(
                        EquipmentReminderAlert(
                            equipmentId = eq.id,
                            customerId = eq.customerId,
                            customerName = custName,
                            equipmentTitle = title,
                            type = EquipmentReminderType.MAINTENANCE_OVERDUE,
                            message = "Preventive maintenance overdue by ${overdue}d (due $dueDateStr • after ${latestLogWithDue.taskSummary})",
                            daysDelta = -overdue,
                            isUrgent = true
                        )
                    )
                } else if (days <= MAINTENANCE_REMINDER_WINDOW_DAYS) {
                    alerts.add(
                        EquipmentReminderAlert(
                            equipmentId = eq.id,
                            customerId = eq.customerId,
                            customerName = custName,
                            equipmentTitle = title,
                            type = EquipmentReminderType.MAINTENANCE_DUE_SOON,
                            message = "Preventive maintenance due in ${days}d ($dueDateStr)",
                            daysDelta = days,
                            isUrgent = days <= 7L
                        )
                    )
                }
            }
        }
        return alerts.sortedWith(
            compareByDescending<EquipmentReminderAlert> { it.isUrgent }
                .thenBy { it.daysDelta }
        )
    }

    fun evaluatePortfolioEquipmentIntelligence(
        equipmentList: List<PoolEquipment>,
        customers: List<Customer>,
        nowMillis: Long = System.currentTimeMillis()
    ): PortfolioEquipmentIntelligence {
        val hardwareOnly = equipmentList.filterNot { EquipmentCategory.isSitePhotoRecord(it) }
        val namesById = customers.associate { it.id to it.name }
        var activeWarranties = 0
        var expiringSoon = 0
        var expired = 0
        var aiScanned = 0

        for (eq in hardwareOnly) {
            if (eq.aiScannedDataPlate) aiScanned++
            when (evaluateWarrantyStatus(eq.warrantyExpirationMillis, nowMillis).level) {
                WarrantyStatusLevel.ACTIVE -> activeWarranties++
                WarrantyStatusLevel.EXPIRING_SOON -> expiringSoon++
                WarrantyStatusLevel.EXPIRED -> expired++
                WarrantyStatusLevel.UNKNOWN -> Unit
            }
        }

        val reminders = evaluateRemindersForEquipment(hardwareOnly, namesById, nowMillis)
        val maintenanceAlerts = reminders.count {
            it.type == EquipmentReminderType.MAINTENANCE_OVERDUE || it.type == EquipmentReminderType.MAINTENANCE_DUE_SOON
        }
        val topManufacturers = hardwareOnly
            .map { it.manufacturer.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        return PortfolioEquipmentIntelligence(
            totalEquipmentCount = hardwareOnly.size,
            customersWithEquipmentCount = hardwareOnly.map { it.customerId }.distinct().size,
            aiScannedCount = aiScanned,
            activeWarrantiesCount = activeWarranties,
            expiringSoonWarrantiesCount = expiringSoon,
            expiredWarrantiesCount = expired,
            maintenanceRemindersCount = maintenanceAlerts,
            topManufacturers = topManufacturers,
            urgentReminders = reminders
        )
    }

    // ---- Date Helpers (ISO YYYY-MM-DD for clear editing & parsing) ----

    fun parseIsoDateToMillis(isoDate: String): Long? {
        val clean = isoDate.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(clean)?.time
        }.getOrNull()
    }

    fun formatIsoDate(millis: Long?): String {
        if (millis == null || millis <= 0L) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    fun formatShortDate(millis: Long?): String {
        if (millis == null || millis <= 0L) return "Not set"
        val fmt = SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    fun addYearsToDateMillis(baseMillis: Long, years: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = baseMillis
            add(Calendar.YEAR, years)
        }
        return cal.timeInMillis
    }

    fun addMonthsToDateMillis(baseMillis: Long, months: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = baseMillis
            add(Calendar.MONTH, months)
        }
        return cal.timeInMillis
    }

    // ---- JSON Serialization / Deserialization Helpers ----

    fun parsePhotos(json: String): List<EquipmentPhotoEntry> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val uri = obj.optString("uri").trim()
                if (uri.isEmpty()) return@mapNotNull null
                EquipmentPhotoEntry(
                    uri = uri,
                    caption = obj.optString("caption", "Equipment photo"),
                    takenAtMillis = obj.optLong("takenAtMillis", System.currentTimeMillis()),
                    isDataPlate = obj.optBoolean("isDataPlate", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializePhotos(photos: List<EquipmentPhotoEntry>): String {
        val arr = JSONArray()
        photos.forEach { p ->
            if (p.uri.isNotBlank()) {
                arr.put(
                    JSONObject().apply {
                        put("uri", p.uri.trim())
                        put("caption", p.caption.trim().take(120))
                        put("takenAtMillis", p.takenAtMillis)
                        put("isDataPlate", p.isDataPlate)
                    }
                )
            }
        }
        return arr.toString()
    }

    const val MAX_SITE_PHOTO_JSON_CHARS = 180_000

    fun parseSitePhotos(json: String): List<CustomerSitePhoto> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val uri = obj.optString("uri").trim()
                val thumb = obj.optString("thumbDataUrl").trim()
                if (uri.isEmpty() && thumb.isEmpty()) return@mapNotNull null
                CustomerSitePhoto(
                    id = obj.optString("id", "sph_$idx").ifBlank { "sph_$idx" },
                    uri = uri,
                    thumbDataUrl = thumb,
                    category = SitePhotoCategory.fromString(obj.optString("category")),
                    caption = obj.optString("caption", ""),
                    takenAtMillis = obj.optLong("takenAtMillis", 0L).takeIf { it > 0L } ?: System.currentTimeMillis(),
                    uploadedBy = obj.optString("uploadedBy", "")
                )
            }.sortedByDescending { it.takenAtMillis }
        }.getOrDefault(emptyList())
    }

    fun serializeSitePhotos(photos: List<CustomerSitePhoto>): String {
        val arr = JSONArray()
        var runningChars = 2
        photos.sortedByDescending { it.takenAtMillis }.forEach { photo ->
            val safeUri = photo.uri.trim()
            if (safeUri.isEmpty() && photo.thumbDataUrl.isBlank()) return@forEach
            val includeThumb = photo.thumbDataUrl.isNotBlank() &&
                (runningChars + photo.thumbDataUrl.length) <= MAX_SITE_PHOTO_JSON_CHARS
            val obj = JSONObject().apply {
                put("id", photo.id.ifBlank { "sph_${photo.takenAtMillis}" })
                put("uri", safeUri)
                if (includeThumb) put("thumbDataUrl", photo.thumbDataUrl.trim())
                put("category", photo.category.name)
                put("caption", photo.caption.trim().take(140))
                put("takenAtMillis", photo.takenAtMillis)
                put("uploadedBy", photo.uploadedBy.trim().take(80))
            }
            val encoded = obj.toString()
            runningChars += encoded.length + 1
            arr.put(obj)
        }
        return arr.toString()
    }

    fun parseReplacementParts(json: String): List<EquipmentReplacementPart> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val name = obj.optString("partName").trim()
                if (name.isEmpty()) return@mapNotNull null
                EquipmentReplacementPart(
                    partName = name,
                    partNumber = obj.optString("partNumber", ""),
                    quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
                    notes = obj.optString("notes", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun serializeReplacementParts(parts: List<EquipmentReplacementPart>): String {
        val arr = JSONArray()
        parts.forEach { part ->
            if (part.partName.isNotBlank()) {
                arr.put(
                    JSONObject().apply {
                        put("partName", part.partName.trim().take(120))
                        put("partNumber", part.partNumber.trim().take(80))
                        put("quantity", part.quantity.coerceIn(1, 999))
                        put("notes", part.notes.trim().take(240))
                    }
                )
            }
        }
        return arr.toString()
    }

    fun parseMaintenanceHistory(json: String): List<EquipmentMaintenanceLog> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val task = obj.optString("taskSummary").trim()
                if (task.isEmpty()) return@mapNotNull null
                val due = if (obj.has("nextDueDateMillis") && !obj.isNull("nextDueDateMillis")) {
                    obj.optLong("nextDueDateMillis", 0L).takeIf { it > 0L }
                } else null
                EquipmentMaintenanceLog(
                    id = obj.optString("id", "mnt_$idx"),
                    dateMillis = obj.optLong("dateMillis", System.currentTimeMillis()),
                    technicianName = obj.optString("technicianName", ""),
                    taskSummary = task,
                    nextDueDateMillis = due,
                    notes = obj.optString("notes", "")
                )
            }.sortedByDescending { it.dateMillis }
        }.getOrDefault(emptyList())
    }

    fun serializeMaintenanceHistory(logs: List<EquipmentMaintenanceLog>): String {
        val arr = JSONArray()
        logs.sortedByDescending { it.dateMillis }.forEach { log ->
            if (log.taskSummary.isNotBlank()) {
                arr.put(
                    JSONObject().apply {
                        put("id", log.id)
                        put("dateMillis", log.dateMillis)
                        put("technicianName", log.technicianName.trim().take(80))
                        put("taskSummary", log.taskSummary.trim().take(160))
                        if (log.nextDueDateMillis != null && log.nextDueDateMillis > 0L) {
                            put("nextDueDateMillis", log.nextDueDateMillis)
                        }
                        put("notes", log.notes.trim().take(300))
                    }
                )
            }
        }
        return arr.toString()
    }

    /**
     * Synthesizes a structured Customer.equipmentNotes string from digital PoolEquipment records
     * so legacy, summary, and web portal views immediately show updated equipment info.
     */
    fun synthesizeEquipmentNotes(equipmentList: List<PoolEquipment>): String {
        val hardwareList = equipmentList.filterNot { EquipmentCategory.isSitePhotoRecord(it) }
        if (hardwareList.isEmpty()) return ""
        val parts = mutableListOf<String>()
        val byCat = hardwareList.groupBy { it.category.lowercase().trim() }

        fun formatItem(eq: PoolEquipment): String {
            val brandModel = listOf(eq.manufacturer.trim(), eq.modelNumber.trim()).filter { it.isNotEmpty() }.joinToString(" ")
            return when {
                brandModel.isNotEmpty() && eq.horsepowerOrCapacity.isNotBlank() -> "$brandModel (${eq.horsepowerOrCapacity.trim()})"
                brandModel.isNotEmpty() -> brandModel
                eq.horsepowerOrCapacity.isNotBlank() -> eq.horsepowerOrCapacity.trim()
                else -> eq.category
            }
        }

        byCat["pump"]?.firstOrNull()?.let { parts.add("Pump: ${formatItem(it)}") }
        byCat["filter"]?.firstOrNull()?.let { parts.add("Filter: ${formatItem(it)}") }
        byCat["heater"]?.firstOrNull()?.let { parts.add("Heater: ${formatItem(it)}") }
        byCat["salt chlorinator"]?.firstOrNull()?.let { parts.add("Sanitizer: ${formatItem(it)}") }
        byCat["automation"]?.firstOrNull()?.let { parts.add("Automation: ${formatItem(it)}") }
        byCat["cleaner"]?.firstOrNull()?.let { parts.add("Cleaner: ${formatItem(it)}") }

        val serials = hardwareList.mapNotNull { it.serialNumber.trim().takeIf { s -> s.isNotEmpty() } }.distinct()
        if (serials.isNotEmpty()) {
            parts.add("Serial: ${serials.joinToString(", ")}")
        }

        val repParts = hardwareList.flatMap { parseReplacementParts(it.replacementPartsJson).map { p -> p.partName.trim() } }.distinct().filter { it.isNotEmpty() }
        if (repParts.isNotEmpty()) {
            parts.add("Part#: ${repParts.joinToString(", ")}")
        }

        val standardKeys = setOf("pump", "filter", "heater", "salt chlorinator", "automation", "cleaner")
        val otherItems = hardwareList.filter { it.category.lowercase().trim() !in standardKeys }
        if (otherItems.isNotEmpty()) {
            val otherStr = otherItems.joinToString(", ") { formatItem(it) }
            parts.add("Notes: $otherStr")
        }

        return parts.joinToString(" | ").take(500)
    }
}
