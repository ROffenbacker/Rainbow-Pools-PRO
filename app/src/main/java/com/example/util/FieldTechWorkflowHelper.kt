package com.example.util

import androidx.compose.runtime.Immutable
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Immutable
data class SkipStopRecord(
    val reason: String,
    val note: String = "",
    val photoUri: String = "",
    val skippedAtMillis: Long = 0L,
    val skippedByTech: String = ""
)

@Immutable
data class LastVisitSnapshot(
    val report: ServiceReport,
    val relativeDateLabel: String,
    val formattedDateLabel: String,
    val poolSpecLabel: String,
    val chemicalsSummary: String
)

/**
 * Pure domain helpers for Cleaning Tech field workflows:
 * 1. Skip / Unable-to-Service stop encoding (persisted cleanly in RouteStop.notes with zero schema migration)
 * 2. One-tap Equipment Issue / Repair Flagging presets
 * 3. Last Visit Snapshot summarization for Service Pool screen
 */
object FieldTechWorkflowHelper {

    private const val SKIP_PREFIX = "SKIPPED|"

    val SKIP_STOP_REASONS: List<String> = listOf(
        "Locked Gate",
        "Dog / Pet Out",
        "Lightning / Storm",
        "Pool Under Repair",
        "Homeowner Requested Skip",
        "Blocked Driveway / No Access",
        "Other"
    )

    val EQUIPMENT_ISSUE_PRESETS: List<String> = listOf(
        "Leaking Pump / Seal",
        "High Filter PSI / Needs Clean",
        "Salt Cell Low / Scaling",
        "Broken Skimmer / Basket",
        "Heater / Automation Error",
        "Green Pool / Algae Bloom",
        "Deck / Gate / Safety Hazard"
    )

    private fun sanitizeField(value: String): String =
        value.trim().replace("|", "/").replace("\n", " ").take(240)

    fun encodeSkipStopNote(
        reason: String,
        note: String = "",
        photoUri: String = "",
        skippedAtMillis: Long = System.currentTimeMillis(),
        skippedByTech: String = ""
    ): String {
        val cleanReason = sanitizeField(reason.ifBlank { "Unable to Access" })
        val cleanNote = sanitizeField(note)
        val cleanPhoto = photoUri.trim().replace("|", "")
        val cleanTech = sanitizeField(skippedByTech)
        return listOf(
            "SKIPPED",
            cleanReason,
            skippedAtMillis.toString(),
            cleanTech,
            cleanPhoto,
            cleanNote
        ).joinToString("|")
    }

    fun parseSkipStopNote(rawNotes: String?): SkipStopRecord? {
        val trimmed = rawNotes?.trim().orEmpty()
        if (!trimmed.startsWith(SKIP_PREFIX)) return null
        val parts = trimmed.split("|", limit = 6)
        if (parts.size < 3) return null
        val reason = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "Unable to Access" }
        val ts = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: 0L
        val tech = parts.getOrNull(3)?.trim().orEmpty()
        val photo = parts.getOrNull(4)?.trim().orEmpty()
        val note = parts.getOrNull(5)?.trim().orEmpty()
        return SkipStopRecord(
            reason = reason,
            note = note,
            photoUri = photo,
            skippedAtMillis = ts,
            skippedByTech = tech
        )
    }

    fun isSkipStopNote(rawNotes: String?): Boolean =
        rawNotes?.trim()?.startsWith(SKIP_PREFIX) == true

    fun buildSkipStopSmsBody(
        customerName: String,
        reason: String,
        note: String,
        companyName: String
    ): String {
        val firstName = customerName.trim().split(" ").firstOrNull().orEmpty().ifBlank { "there" }
        val brand = companyName.trim().ifBlank { "Rainbow Pools" }
        val extra = note.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        return "Hi $firstName, your $brand technician stopped by for your scheduled pool service today but was unable to service the pool due to: $reason$extra. Please reply to let us know when we can regain access or reschedule. Thank you!"
    }

    fun buildLastVisitSnapshot(
        customer: Customer,
        allReports: List<ServiceReport>,
        nowMillis: Long = System.currentTimeMillis()
    ): LastVisitSnapshot? {
        val customerReports = allReports
            .filter { it.customerId == customer.id }
            .sortedByDescending { it.serviceTimestamp }
        if (customerReports.isEmpty()) return null

        // Prefer the most recent visit from a prior day so the tech sees last week's readings
        // even if they already started/saved a draft today; fall back to latest if only 1 report exists.
        val startOfTodayMillis = run {
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        }
        val report = customerReports.firstOrNull { it.serviceTimestamp < startOfTodayMillis }
            ?: customerReports.first()

        val daysAgo = TimeUnit.MILLISECONDS.toDays((nowMillis - report.serviceTimestamp).coerceAtLeast(0L)).toInt()
        val relativeLabel = when {
            report.serviceTimestamp >= startOfTodayMillis -> "Earlier today"
            daysAgo <= 1 -> "Yesterday"
            daysAgo < 14 -> "$daysAgo days ago"
            else -> "${daysAgo / 7}w ago"
        }
        val dateLabel = SimpleDateFormat("MMM d", Locale.US).format(Date(report.serviceTimestamp))

        val gallonsK = if (customer.poolGallons >= 1000) {
            val k = customer.poolGallons / 1000.0
            if (k % 1.0 == 0.0) "${k.toInt()}k gal" else "${String.format(Locale.US, "%.1f", k)}k gal"
        } else {
            "${customer.poolGallons} gal"
        }
        val poolTypeClean = customer.poolType.ifBlank { "Chlorine" }
        val specLabel = "$gallonsK • $poolTypeClean"

        val doses = mutableListOf<String>()
        if (report.liquidChlorineOz > 0.0) {
            val gal = report.liquidChlorineOz / 128.0
            doses += if (gal >= 0.5) "${String.format(Locale.US, "%.1f", gal)} gal Cl" else "${report.liquidChlorineOz.toInt()} oz Cl"
        }
        if (report.muriaticAcidOz > 0.0) {
            doses += "${report.muriaticAcidOz.toInt()} oz Acid"
        }
        if (report.trichlorTabsCount > 0) {
            doses += "${report.trichlorTabsCount} Tabs"
        }
        if (report.shockLbs > 0.0) {
            doses += "${String.format(Locale.US, "%.1f", report.shockLbs)} lb Shock"
        }
        if (report.bakingSodaLbs > 0.0) {
            doses += "${String.format(Locale.US, "%.1f", report.bakingSodaLbs)} lb Bicarb"
        }
        if (report.saltLbs > 0.0) {
            doses += "${report.saltLbs.toInt()} lb Salt"
        }
        val chemSummary = if (doses.isEmpty()) "No chems dosed" else doses.joinToString(" • ")

        return LastVisitSnapshot(
            report = report,
            relativeDateLabel = relativeLabel,
            formattedDateLabel = dateLabel,
            poolSpecLabel = specLabel,
            chemicalsSummary = chemSummary
        )
    }
}
