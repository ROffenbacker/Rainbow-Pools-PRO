package com.example.util

import android.content.Context
import android.content.Intent
import com.example.data.model.ServiceReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportShareHelper {

    fun formatReportText(report: ServiceReport, companyName: String = "Rainbow Pools"): String {
        val dateFormat = SimpleDateFormat("EEEE, MMM d, yyyy 'at' h:mm a", Locale.getDefault())
        val formattedDate = dateFormat.format(Date(report.serviceTimestamp))

        return buildString {
            appendLine("🏊 $companyName - Service Report")
            appendLine("==========================================")
            appendLine("Customer: ${report.customerName}")
            appendLine("Address: ${report.address}")
            appendLine("Service Date: $formattedDate")
            appendLine("Technician: ${report.technicianName}")
            appendLine()
            appendLine("🧪 WATER CHEMISTRY READINGS:")
            appendLine("• Free Chlorine: ${report.freeChlorine} ppm (Ideal: 2.0 - 4.0)")
            appendLine("• Total Chlorine: ${report.totalChlorine} ppm")
            appendLine("• pH Level: ${report.pH} (Ideal: 7.2 - 7.6)")
            appendLine("• Total Alkalinity: ${report.totalAlkalinity} ppm (Ideal: 80 - 120)")
            appendLine("• Calcium Hardness: ${report.calciumHardness} ppm")
            appendLine("• Cyanuric Acid: ${report.cyanuricAcid} ppm")
            if (report.saltPpm > 0) {
                appendLine("• Salt Level: ${report.saltPpm} ppm (Ideal: 2700 - 3400)")
            }
            appendLine("• Water Clarity: ${report.waterClarity}")
            appendLine("• Water Temp: ${report.waterTempF}°F")
            appendLine()

            appendLine("🧴 CHEMICALS ADDED TODAY:")
            val chemicals = mutableListOf<String>()
            if (report.liquidChlorineOz > 0) chemicals.add("• Liquid Chlorine: ${report.liquidChlorineOz} fl oz")
            if (report.muriaticAcidOz > 0) chemicals.add("• Muriatic Acid: ${report.muriaticAcidOz} fl oz")
            if (report.trichlorTabsCount > 0) chemicals.add("• 3\" Trichlor Tabs: ${report.trichlorTabsCount} added")
            if (report.shockLbs > 0) chemicals.add("• Cal-Hypo Shock: ${report.shockLbs} lbs")
            if (report.bakingSodaLbs > 0) chemicals.add("• Sodium Bicarb: ${report.bakingSodaLbs} lbs")
            if (report.saltLbs > 0) chemicals.add("• Pool Salt: ${report.saltLbs} lbs")
            if (report.algaecideOz > 0) chemicals.add("• Algaecide: ${report.algaecideOz} fl oz")

            if (chemicals.isEmpty()) {
                appendLine("• All chemical levels balanced - no additions needed.")
            } else {
                chemicals.forEach { appendLine(it) }
            }
            appendLine()

            appendLine("✅ SERVICE CHECKLIST:")
            appendLine("${if (report.skimmerBasketsEmptied) "☑" else "☐"} Skimmer baskets emptied")
            appendLine("${if (report.pumpBasketEmptied) "☑" else "☐"} Pump strainer basket cleared")
            appendLine("${if (report.surfaceSkimmed) "☑" else "☐"} Pool surface skimmed & debris removed")
            appendLine("${if (report.wallsBrushed) "☑" else "☐"} Walls, steps & tile line brushed")
            appendLine("${if (report.vacuumedOrRoboticChecked) "☑" else "☐"} Bottom vacuumed / cleaner inspected")
            appendLine("${if (report.equipmentInspected) "☑" else "☐"} Equipment inspected (Filter PSI: ${report.filterPressurePsi})")
            if (report.filterBackwashed) {
                appendLine("☑ Filter backwashed / grids rinsed")
            }
            appendLine("${if (report.gateLockedOnDeparture) "☑" else "☐"} Yard gate securely latched & locked")
            appendLine()

            if (report.technicianNotes.isNotBlank()) {
                appendLine("📝 TECHNICIAN OBSERVATIONS:")
                appendLine(report.technicianNotes)
                appendLine()
            }

            appendLine("Thank you for choosing $companyName! Your pool is safe, clean, and swimmer-ready.")
        }
    }

    fun shareReport(context: Context, report: ServiceReport, companyName: String = "Rainbow Pools") {
        val shareText = formatReportText(report, companyName)
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_SUBJECT, "Pool Service Report: ${report.customerName} - Rainbow Pools")
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        val chooser = Intent.createChooser(sendIntent, "Send Service Report to Customer")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
