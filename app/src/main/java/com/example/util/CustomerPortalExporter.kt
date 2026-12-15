package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.BodyOfWater
import com.example.data.model.CompanyBranding
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates branded downloadable Pool Service Report PDFs and Commercial Health-Department
 * Compliance Records (PDF & CSV) saved inside `cache/exports/` and shared via FileProvider.
 */
object CustomerPortalExporter {

    private const val PAGE_WIDTH = 612   // US Letter 8.5 in * 72 pt
    private const val PAGE_HEIGHT = 792  // US Letter 11 in * 72 pt
    private const val MARGIN = 36f

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun parseBrandColor(hex: String, fallback: Int): Int {
        return runCatching {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(clean)
        }.getOrDefault(fallback)
    }

    private fun sanitizeFileToken(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36).ifBlank { "pool" }
    }

    /**
     * Generates a white-label branded PDF Service Report ready for download, printing, or sharing.
     */
    fun exportBrandedServiceReportPdf(
        context: Context,
        customer: Customer,
        report: ServiceReport,
        branding: CompanyBranding,
        companyParams: CompanyChemicalParameters
    ): Result<Uri> = runCatching {
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            val primaryColor = parseBrandColor(branding.primaryColorHex, Color.rgb(2, 132, 199))
            val accentColor = parseBrandColor(branding.accentColorHex, Color.rgb(14, 165, 233))
            val brandName = branding.companyName.ifBlank { "Rainbow Pools" }

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            val whiteTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(225, 255, 255, 255)
                textSize = 11f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryColor
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(51, 65, 85)
                textSize = 10.5f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 9.5f
            }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(248, 250, 252)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(226, 232, 240)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val okBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(22, 163, 74)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val warnBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(217, 119, 6)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            // Branded Header Banner
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 98f, headerPaint)
            canvas.drawRect(0f, 94f, PAGE_WIDTH.toFloat(), 100f, accentPaint)
            canvas.drawText(brandName.uppercase(Locale.US), MARGIN, 40f, whiteTitlePaint)
            val headline = if (report.waterClarity.contains("Clear", ignoreCase = true)) {
                "Your pool is now sparkling clean! • Official Service Report"
            } else {
                "Pool Service & Water Quality Report"
            }
            canvas.drawText(headline, MARGIN, 62f, whiteSubPaint)
            val dateStr = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.US)
                .format(Date(report.serviceTimestamp))
            canvas.drawText("Service Date: $dateStr", MARGIN, 80f, whiteSubPaint)

            var y = 122f

            // Property & Technician Info Box
            val infoRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f)
            canvas.drawRoundRect(infoRect, 8f, 8f, cardBgPaint)
            canvas.drawRoundRect(infoRect, 8f, 8f, borderPaint)

            canvas.drawText("Customer: ${customer.name}", MARGIN + 12f, y + 20f, bodyBoldPaint)
            canvas.drawText("Location: ${customer.address.ifBlank { report.address }}", MARGIN + 12f, y + 37f, bodyPaint)
            canvas.drawText(
                "Pool Specs: ${customer.poolType} • %,d gal • ${customer.surfaceType}".format(Locale.US, customer.poolGallons),
                MARGIN + 12f,
                y + 54f,
                mutedPaint
            )
            canvas.drawText("Technician: ${report.technicianName}", 360f, y + 20f, bodyBoldPaint)
            canvas.drawText("Water Clarity: ${report.waterClarity}", 360f, y + 37f, okBadgePaint)
            if (report.bodyOfWaterName.isNotBlank()) {
                canvas.drawText("Body: ${report.bodyOfWaterName}", 360f, y + 54f, mutedPaint)
            }

            y += 88f

            // Water Chemistry Readings Section
            canvas.drawText("WATER CHEMISTRY READINGS", MARGIN, y, sectionPaint)
            y += 14f

            val readings = buildList {
                add(Triple("Free Chlorine", "${String.format(Locale.US, "%.1f", report.freeChlorine)} ppm", "2.0 – 4.0 ppm"))
                add(Triple("Total Chlorine", "${String.format(Locale.US, "%.1f", report.totalChlorine)} ppm", "2.0 – 4.0 ppm"))
                add(Triple("pH Level", String.format(Locale.US, "%.2f", report.pH), "7.2 – 7.6"))
                add(Triple("Total Alkalinity", "${report.totalAlkalinity} ppm", "80 – 120 ppm"))
                add(Triple("Calcium Hardness", "${report.calciumHardness} ppm", "200 – 400 ppm"))
                add(Triple("Cyanuric Acid (CYA)", "${report.cyanuricAcid} ppm", "30 – 50 ppm"))
                if (report.saltPpm > 0) {
                    add(Triple("Salt Level", "${report.saltPpm} ppm", "2,700 – 3,400 ppm"))
                }
                add(Triple("Water Temperature", "${report.waterTempF} °F", "Recorded"))
                add(Triple("Filter Pressure", "${report.filterPressurePsi} PSI", "< 24 PSI"))
                if (report.flowRateGpm > 0.0) {
                    add(Triple("Circulation Flow Rate", "${String.format(Locale.US, "%.0f", report.flowRateGpm)} GPM", "Commercial Log"))
                }
            }

            // Table Header
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, cardBgPaint)
            canvas.drawText("Parameter", MARGIN + 10f, y + 14f, bodyBoldPaint)
            canvas.drawText("Measured", 240f, y + 14f, bodyBoldPaint)
            canvas.drawText("Ideal Range", 360f, y + 14f, bodyBoldPaint)
            canvas.drawText("Status", 495f, y + 14f, bodyBoldPaint)
            y += 24f

            readings.forEach { (param, measured, ideal) ->
                val isOk = when (param) {
                    "Free Chlorine" -> report.freeChlorine in 1.5..5.0
                    "pH Level" -> report.pH in 7.2..7.65
                    "Total Alkalinity" -> report.totalAlkalinity in 80..125
                    "Calcium Hardness" -> report.calciumHardness in 180..420
                    "Cyanuric Acid (CYA)" -> report.cyanuricAcid in 20..80
                    "Filter Pressure" -> report.filterPressurePsi < 24
                    else -> true
                }
                canvas.drawText(param, MARGIN + 10f, y + 12f, bodyPaint)
                canvas.drawText(measured, 240f, y + 12f, bodyBoldPaint)
                canvas.drawText(ideal, 360f, y + 12f, mutedPaint)
                canvas.drawText(if (isOk) "IDEAL" else "ADJUST", 495f, y + 12f, if (isOk) okBadgePaint else warnBadgePaint)
                y += 18f
            }

            y += 16f

            // Chemicals Added & Services Performed (2 columns)
            canvas.drawText("CHEMICALS ADDED", MARGIN, y, sectionPaint)
            canvas.drawText("SERVICES PERFORMED", 320f, y, sectionPaint)
            y += 16f

            val chems = buildList {
                if (report.liquidChlorineOz > 0) add("${companyParams.formatLiquidChlorine(report.liquidChlorineOz)} Liquid Chlorine")
                if (report.muriaticAcidOz > 0) add("${companyParams.formatMuriaticAcid(report.muriaticAcidOz)} Muriatic Acid")
                if (report.trichlorTabsCount > 0) add("${report.trichlorTabsCount} Trichlor Tabs")
                if (report.shockLbs > 0) add("${companyParams.formatShock(report.shockLbs)} Cal-Hypo Shock")
                if (report.bakingSodaLbs > 0) add("${companyParams.formatBakingSoda(report.bakingSodaLbs)} Sodium Bicarbonate")
                if (report.saltLbs > 0) add("${companyParams.formatSalt(report.saltLbs)} Solar Pool Salt")
                if (report.algaecideOz > 0) add("${String.format(Locale.US, "%.0f", report.algaecideOz)} oz Algaecide")
                if (isEmpty()) add("Water balanced — no extra dosages needed")
            }

            val checks = buildList {
                if (report.skimmerBasketsEmptied) add("✓ Skimmer baskets emptied")
                if (report.pumpBasketEmptied) add("✓ Pump strainer basket cleared")
                if (report.surfaceSkimmed) add("✓ Pool surface netted & skimmed")
                if (report.wallsBrushed) add("✓ Walls, steps & tile brushed")
                if (report.vacuumedOrRoboticChecked) add("✓ Pool floor vacuumed / cleaner checked")
                if (report.filterBackwashed) add("✓ Filter backwashed / rinsed")
                if (report.equipmentInspected) add("✓ Pump & pad equipment inspected")
                if (report.gateLockedOnDeparture) add("✓ Gate securely latched on departure")
            }

            var leftY = y
            chems.forEach { chem ->
                canvas.drawText("• $chem", MARGIN + 4f, leftY, bodyPaint)
                leftY += 16f
            }

            var rightY = y
            checks.forEach { check ->
                canvas.drawText(check, 320f, rightY, bodyPaint)
                rightY += 16f
            }

            y = maxOf(leftY, rightY) + 18f

            // Technician Notes
            if (report.technicianNotes.isNotBlank() && y < PAGE_HEIGHT - 90f) {
                canvas.drawText("TECHNICIAN NOTES", MARGIN, y, sectionPaint)
                y += 16f
                val noteLines = wrapText(report.technicianNotes.trim(), 86)
                noteLines.take(4).forEach { line ->
                    canvas.drawText(line, MARGIN + 4f, y, bodyPaint)
                    y += 15f
                }
            }

            // Branded Footer
            val footerY = PAGE_HEIGHT - 34f
            canvas.drawLine(MARGIN, footerY - 14f, PAGE_WIDTH - MARGIN, footerY - 14f, borderPaint)
            val contactLine = listOfNotNull(
                brandName,
                branding.supportPhone.takeIf { it.isNotBlank() },
                branding.supportEmail.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            canvas.drawText(contactLine, MARGIN, footerY, mutedPaint)
            canvas.drawText("Generated by Client Portal", PAGE_WIDTH - 156f, footerY, mutedPaint)

            pdf.finishPage(page)

            val fileName = "service_report_${sanitizeFileToken(customer.name)}_${System.currentTimeMillis()}.pdf"
            val file = File(exportsDir(context), fileName)
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } finally {
            pdf.close()
        }
    }

    /**
     * Generates an official Commercial Aquatic Compliance Log PDF for health-department audits.
     */
    fun exportCommercialCompliancePdf(
        context: Context,
        customer: Customer,
        summary: CommercialComplianceSummary,
        bodiesOfWater: List<BodyOfWater>,
        branding: CompanyBranding
    ): Result<Uri> = runCatching {
        val pdf = PdfDocument()
        try {
            val primaryColor = parseBrandColor(branding.primaryColorHex, Color.rgb(15, 118, 110))
            val brandName = branding.companyName.ifBlank { "Rainbow Pools" }

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
            val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                textSize = 10f
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(51, 65, 85)
                textSize = 9f
            }
            val passPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(22, 163, 74)
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 38, 38)
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rowTintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 250, 252) }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 232, 240); strokeWidth = 1f }

            val rowsPerPage = 24
            val chunks = if (summary.rows.isEmpty()) listOf(emptyList()) else summary.rows.chunked(rowsPerPage)

            chunks.forEachIndexed { pageIdx, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 76f, headerPaint)
                canvas.drawText("COMMERCIAL AQUATIC COMPLIANCE LOG", MARGIN, 30f, whiteTitle)
                canvas.drawText(
                    "${summary.facilityName} • ${customer.address} • Serviced by $brandName",
                    MARGIN,
                    49f,
                    whiteSub
                )
                val exportDate = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US).format(Date())
                canvas.drawText(
                    "Exported: $exportDate • Compliance Score: ${String.format(Locale.US, "%.1f", summary.complianceRatePercent)}% (${summary.compliantLogs}/${summary.totalLogs} compliant) • Page ${pageIdx + 1}/${chunks.size}",
                    MARGIN,
                    65f,
                    whiteSub
                )

                var y = 96f
                if (pageIdx == 0 && bodiesOfWater.isNotEmpty()) {
                    canvas.drawText("Registered Bodies of Water:", MARGIN, y, boldPaint)
                    y += 14f
                    bodiesOfWater.take(5).forEach { b ->
                        val spec = "• ${b.name} (${b.waterType}, %,d gal) — Target pH ${b.targetPh}, Cl ${b.targetChlorine} ppm, Min Flow ${b.minFlowRateGpm.toInt()} GPM, Max ${b.maxFilterPressurePsi.toInt()} PSI"
                            .format(Locale.US, b.gallons)
                        canvas.drawText(spec, MARGIN + 4f, y, bodyPaint)
                        y += 13f
                    }
                    y += 8f
                }

                // Table header
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, rowTintPaint)
                canvas.drawText("Date / Time", MARGIN + 4f, y + 12f, boldPaint)
                canvas.drawText("Body", 148f, y + 12f, boldPaint)
                canvas.drawText("Cl", 242f, y + 12f, boldPaint)
                canvas.drawText("pH", 276f, y + 12f, boldPaint)
                canvas.drawText("Alk", 312f, y + 12f, boldPaint)
                canvas.drawText("Temp", 346f, y + 12f, boldPaint)
                canvas.drawText("GPM", 386f, y + 12f, boldPaint)
                canvas.drawText("PSI", 422f, y + 12f, boldPaint)
                canvas.drawText("Status", 456f, y + 12f, boldPaint)
                canvas.drawText("Operator", 514f, y + 12f, boldPaint)
                y += 22f

                if (pageRows.isEmpty()) {
                    canvas.drawText("No commercial service logs recorded yet for this facility.", MARGIN + 6f, y + 12f, bodyPaint)
                } else {
                    pageRows.forEachIndexed { idx, row ->
                        if (idx % 2 == 1) {
                            canvas.drawRect(MARGIN, y - 4f, PAGE_WIDTH - MARGIN, y + 16f, rowTintPaint)
                        }
                        canvas.drawText(row.formattedDateTime.take(18), MARGIN + 4f, y + 9f, bodyPaint)
                        canvas.drawText(row.bodyOfWaterName.take(14), 148f, y + 9f, bodyPaint)
                        canvas.drawText(String.format(Locale.US, "%.1f", row.freeChlorine), 242f, y + 9f, bodyPaint)
                        canvas.drawText(String.format(Locale.US, "%.2f", row.pH), 276f, y + 9f, bodyPaint)
                        canvas.drawText("${row.totalAlkalinity}", 312f, y + 9f, bodyPaint)
                        canvas.drawText("${row.waterTempF}°", 346f, y + 9f, bodyPaint)
                        canvas.drawText(if (row.flowRateGpm > 0) "${row.flowRateGpm.toInt()}" else "—", 386f, y + 9f, bodyPaint)
                        canvas.drawText("${row.filterPressurePsi}", 422f, y + 9f, bodyPaint)
                        canvas.drawText(if (row.isCompliant) "PASS" else "FLAG", 456f, y + 9f, if (row.isCompliant) passPaint else flagPaint)
                        canvas.drawText(row.technicianName.take(12), 514f, y + 9f, bodyPaint)
                        y += 20f
                    }
                }

                val footerY = PAGE_HEIGHT - 28f
                canvas.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, linePaint)
                canvas.drawText(
                    "Health-Department Inspection Record • Standards: Free Cl 1.0–10.0 ppm, pH 7.2–7.8, Flow >= Min GPM, PSI <= Max PSI",
                    MARGIN,
                    footerY,
                    bodyPaint
                )

                pdf.finishPage(page)
            }

            val fileName = "compliance_log_${sanitizeFileToken(summary.facilityName)}_${System.currentTimeMillis()}.pdf"
            val file = File(exportsDir(context), fileName)
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } finally {
            pdf.close()
        }
    }

    /**
     * Generates a spreadsheet-ready CSV Compliance Log for commercial property managers.
     */
    fun exportCommercialComplianceCsv(
        context: Context,
        summary: CommercialComplianceSummary
    ): Result<Uri> = runCatching {
        fun csvCell(value: String): String {
            val escaped = value.replace("\"", "\"\"")
            return "\"$escaped\""
        }

        val sb = StringBuilder()
        sb.appendLine("Facility,DateTime,BodyOfWater,FreeChlorine_ppm,pH,TotalAlkalinity_ppm,WaterTemp_F,FlowRate_GPM,FilterPressure_PSI,WaterClarity,ComplianceStatus,Flags,Technician")
        summary.rows.forEach { r ->
            sb.appendLine(
                listOf(
                    csvCell(summary.facilityName),
                    csvCell(r.formattedDateTime),
                    csvCell(r.bodyOfWaterName),
                    String.format(Locale.US, "%.2f", r.freeChlorine),
                    String.format(Locale.US, "%.2f", r.pH),
                    r.totalAlkalinity.toString(),
                    r.waterTempF.toString(),
                    String.format(Locale.US, "%.1f", r.flowRateGpm),
                    r.filterPressurePsi.toString(),
                    csvCell(r.waterClarity),
                    if (r.isCompliant) "PASS" else "ACTION_REQUIRED",
                    csvCell(r.flags.joinToString("; ")),
                    csvCell(r.technicianName)
                ).joinToString(",")
            )
        }

        val fileName = "compliance_log_${sanitizeFileToken(summary.facilityName)}_${System.currentTimeMillis()}.csv"
        val file = File(exportsDir(context), fileName)
        file.writeText(sb.toString(), Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Launches the standard Android share / download sheet for a FileProvider PDF or CSV document.
     */
    fun shareExportedDocument(
        context: Context,
        uri: Uri,
        mimeType: String,
        subject: String,
        chooserTitle: String
    ) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        for (w in words) {
            if (current.isEmpty()) {
                current.append(w)
            } else if (current.length + 1 + w.length <= maxCharsPerLine) {
                current.append(' ').append(w)
            } else {
                lines += current.toString()
                current.clear()
                current.append(w)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }
}
