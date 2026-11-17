package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportShareHelper {

    const val POOL_PROOF_CID = "pool_proof_graphic"

    fun formatReportDate(timestamp: Long): String {
        val dateFormat = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.getDefault())
        return dateFormat.format(Date(timestamp))
    }

    fun formatShortDate(timestamp: Long): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
        return dateFormat.format(Date(timestamp))
    }

    /**
     * Generates a high-resolution Canvas-rendered Sparkling Clean Pool graphic PNG
     * so every real email inbox (Gmail, Apple Mail, Outlook) renders the proof visual cleanly
     * without relying on <svg> tags which most email clients strip.
     */
    fun createPoolProofBitmap(width: Int = 760, height: Int = 400): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()

        // 1. Sky gradient band
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h * 0.36f,
                intArrayOf(
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#BAE6FD")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h * 0.36f, skyPaint)

        // Warm sunlight glow at top right
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawCircle(w * 0.84f, h * 0.14f, h * 0.14f, sunPaint)
        sunPaint.color = Color.argb(140, 254, 249, 195)
        canvas.drawCircle(w * 0.84f, h * 0.14f, h * 0.065f, sunPaint)

        // 2. Curved Pool Water Surface Path
        val waterTopY = h * 0.29f
        val waterSagY = h * 0.39f
        val waterPath = Path().apply {
            moveTo(0f, waterTopY)
            quadTo(w * 0.5f, waterSagY, w, waterTopY)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, waterTopY, w, h,
                intArrayOf(
                    Color.parseColor("#00A3E0"),
                    Color.parseColor("#0284C7"),
                    Color.parseColor("#0369A1")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(waterPath, waterPaint)

        // 3. Brushed Coping Rim Arc
        val copingPath = Path().apply {
            moveTo(0f, waterTopY)
            quadTo(w * 0.5f, waterSagY, w, waterTopY)
        }
        val copingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 15f
            color = Color.parseColor("#E2E8F0")
        }
        canvas.drawPath(copingPath, copingPaint)

        // 4. Water Shimmer Ripples
        val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 5f
            color = Color.argb(145, 224, 242, 254)
        }
        val r1 = Path().apply {
            moveTo(w * 0.10f, h * 0.48f)
            quadTo(w * 0.32f, h * 0.55f, w * 0.53f, h * 0.46f)
            quadTo(w * 0.74f, h * 0.40f, w * 0.90f, h * 0.52f)
        }
        canvas.drawPath(r1, ripplePaint)

        ripplePaint.strokeWidth = 4.5f
        ripplePaint.color = Color.argb(115, 224, 242, 254)
        val r2 = Path().apply {
            moveTo(w * 0.05f, h * 0.66f)
            quadTo(w * 0.30f, h * 0.75f, w * 0.58f, h * 0.63f)
            quadTo(w * 0.78f, h * 0.56f, w * 0.95f, h * 0.70f)
        }
        canvas.drawPath(r2, ripplePaint)

        // 5. Sparkle Stars on the Water
        val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
        }
        listOf(
            Triple(w * 0.74f, h * 0.54f, 6.5f),
            Triple(w * 0.42f, h * 0.60f, 5.0f),
            Triple(w * 0.55f, h * 0.76f, 6.0f),
            Triple(w * 0.22f, h * 0.55f, 4.5f)
        ).forEach { (sx, sy, radius) ->
            canvas.drawCircle(sx, sy, radius, sparklePaint)
        }

        // 6. Verified Sparkling Pill Badge at bottom
        val pillWidth = w * 0.72f
        val pillHeight = 46f
        val pillLeft = (w - pillWidth) / 2f
        val pillTop = h - 70f
        val pillRect = RectF(pillLeft, pillTop, pillLeft + pillWidth, pillTop + pillHeight)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 6, 21, 57)
        }
        canvas.drawRoundRect(pillRect, 23f, 23f, pillPaint)

        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(180, 125, 211, 252)
        }
        canvas.drawRoundRect(pillRect, 23f, 23f, pillBorderPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val textY = pillRect.centerY() - ((badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f)
        canvas.drawText("✓ VERIFIED SPARKLING CLEAN WATER", w / 2f, textY, badgeTextPaint)

        return bitmap
    }

    fun getPoolProofPngBytes(): ByteArray {
        val bmp = createPoolProofBitmap()
        return ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            bmp.recycle()
            out.toByteArray()
        }
    }

    /**
     * Loads and scales a real captured service photo into crisp JPEG bytes for MIME CID embedding
     * (maxWidth = 840px for direct SMTP dispatch) or smaller preview thumbnail (maxWidth = 420px).
     */
    fun getPhotoJpegBytes(context: Context?, photoUriString: String?, maxWidth: Int = 840, quality: Int = 82): ByteArray? {
        if (context == null || photoUriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(photoUriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val originalBitmap = BitmapFactory.decodeStream(stream) ?: return null
                val targetWidth = minOf(maxWidth, originalBitmap.width.coerceAtLeast(1))
                val scale = targetWidth.toFloat() / originalBitmap.width.coerceAtLeast(1)
                val targetHeight = (originalBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaledBitmap = if (targetWidth < originalBitmap.width) {
                    Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true)
                } else {
                    originalBitmap
                }
                val bytes = ByteArrayOutputStream().use { out ->
                    scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    out.toByteArray()
                }
                if (scaledBitmap !== originalBitmap) scaledBitmap.recycle()
                originalBitmap.recycle()
                bytes
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getBase64Thumbnail(context: Context?, photoUriString: String?): String? {
        val bytes = getPhotoJpegBytes(context, photoUriString, maxWidth = 420, quality = 65) ?: return null
        return if (bytes.size < 70_000) {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } else {
            null
        }
    }

    /**
     * Builds the inline MIME image attachment (real camera photo if present, otherwise the
     * Canvas-rendered Sparkling Clean Pool graphic PNG) so delivered emails match the preview identically.
     */
    fun buildReportInlineAttachment(
        context: Context?,
        report: ServiceReport,
        contentId: String = POOL_PROOF_CID
    ): InlineImageAttachment {
        val photoBytes = getPhotoJpegBytes(context, report.photoUri, maxWidth = 840, quality = 82)
        return if (photoBytes != null) {
            InlineImageAttachment(
                contentId = contentId,
                bytes = photoBytes,
                mimeType = "image/jpeg",
                fileName = "pool-service-proof.jpg"
            )
        } else {
            InlineImageAttachment(
                contentId = contentId,
                bytes = getPoolProofPngBytes(),
                mimeType = "image/png",
                fileName = "sparkling-clean-pool.png"
            )
        }
    }

    private fun escapeHtml(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    private data class ChemMetricSpec(
        val label: String,
        val displayValue: String,
        val statusLabel: String,
        val statusColor: String,
        val statusBg: String,
        val fillPercent: Int
    )

    private fun buildReadingCards(report: ServiceReport): List<ChemMetricSpec> {
        val list = mutableListOf<ChemMetricSpec>()

        val fcStatus = when {
            report.freeChlorine < 1.5 -> Triple("LOW", "#FDE68A", "#3E2E14")
            report.freeChlorine > 5.0 -> Triple("HIGH", "#FCA5A5", "#471C24")
            else -> Triple("IDEAL", "#6EE7B7", "#0C3B3A")
        }
        val fcPct = ((report.freeChlorine / 6.0) * 100.0).toInt().coerceIn(10, 100)
        list.add(ChemMetricSpec("FREE CHLORINE", "${report.freeChlorine} ppm", fcStatus.first, fcStatus.second, fcStatus.third, fcPct))

        val tc = if (report.totalChlorine > 0) report.totalChlorine else report.freeChlorine
        val tcDiff = tc - report.freeChlorine
        val tcStatus = if (tcDiff <= 0.5) {
            Triple("CLEAN", "#6EE7B7", "#0C3B3A")
        } else {
            Triple("COMBINED", "#FDE68A", "#3E2E14")
        }
        val tcPct = ((tc / 6.0) * 100.0).toInt().coerceIn(10, 100)
        list.add(ChemMetricSpec("TOTAL CHLORINE", "$tc ppm", tcStatus.first, tcStatus.second, tcStatus.third, tcPct))

        val phStatus = when {
            report.pH < 7.2 -> Triple("LOW", "#FDE68A", "#3E2E14")
            report.pH > 7.8 -> Triple("HIGH", "#FCA5A5", "#471C24")
            else -> Triple("IDEAL", "#6EE7B7", "#0C3B3A")
        }
        val phPct = (((report.pH - 6.8) / 1.4) * 100.0).toInt().coerceIn(10, 100)
        list.add(ChemMetricSpec("pH BALANCE", "${report.pH}", phStatus.first, phStatus.second, phStatus.third, phPct))

        val alkStatus = when {
            report.totalAlkalinity < 80 -> Triple("LOW", "#FDE68A", "#3E2E14")
            report.totalAlkalinity > 120 -> Triple("HIGH", "#FCA5A5", "#471C24")
            else -> Triple("IDEAL", "#6EE7B7", "#0C3B3A")
        }
        val alkPct = ((report.totalAlkalinity / 160.0) * 100.0).toInt().coerceIn(10, 100)
        list.add(ChemMetricSpec("TOTAL ALKALINITY", "${report.totalAlkalinity} ppm", alkStatus.first, alkStatus.second, alkStatus.third, alkPct))

        if (report.saltPpm > 0) {
            val saltStatus = if (report.saltPpm in 2700..3500) {
                Triple("IDEAL", "#6EE7B7", "#0C3B3A")
            } else {
                Triple("CHECK", "#FDE68A", "#3E2E14")
            }
            val saltPct = ((report.saltPpm / 4200.0) * 100.0).toInt().coerceIn(10, 100)
            list.add(ChemMetricSpec("SALT LEVEL", "${report.saltPpm} ppm", saltStatus.first, saltStatus.second, saltStatus.third, saltPct))
        }

        if (report.cyanuricAcid > 0) {
            val cyaStatus = if (report.cyanuricAcid in 30..60) {
                Triple("IDEAL", "#6EE7B7", "#0C3B3A")
            } else {
                Triple("MONITOR", "#FDE68A", "#3E2E14")
            }
            val cyaPct = ((report.cyanuricAcid / 100.0) * 100.0).toInt().coerceIn(10, 100)
            list.add(ChemMetricSpec("CYA STABILIZER", "${report.cyanuricAcid} ppm", cyaStatus.first, cyaStatus.second, cyaStatus.third, cyaPct))
        }

        if (report.calciumHardness > 0) {
            val chStatus = if (report.calciumHardness in 200..400) {
                Triple("IDEAL", "#6EE7B7", "#0C3B3A")
            } else {
                Triple("ADJUST", "#FDE68A", "#3E2E14")
            }
            val chPct = ((report.calciumHardness / 500.0) * 100.0).toInt().coerceIn(10, 100)
            list.add(ChemMetricSpec("CALCIUM HARDNESS", "${report.calciumHardness} ppm", chStatus.first, chStatus.second, chStatus.third, chPct))
        }

        return list
    }

    private fun computeLsi(report: ServiceReport): Double {
        val tempC = (report.waterTempF.coerceIn(50, 105) - 32.0) * 5.0 / 9.0
        val tempFactor = 0.0176 * tempC + 0.22
        val carbonateAlk = (report.totalAlkalinity - (report.cyanuricAcid / 3.0)).coerceAtLeast(10.0)
        val alkFactor = kotlin.math.log10(carbonateAlk)
        val caFactor = kotlin.math.log10(report.calciumHardness.coerceAtLeast(10).toDouble()) - 0.4
        val tdsFactor = if (report.saltPpm > 1000) 12.2 else 12.1
        return report.pH + tempFactor + caFactor + alkFactor - tdsFactor
    }

    /**
     * Generates the 4-tier Rainbow Pools HTML report engineered with BOTH rich CSS gradients
     * AND email-client-safe tables, inline CSS, bgcolor attributes, and CID/base64 PNG image support
     * so Gmail, Apple Mail, Outlook, and the in-app WebView Preview match seamlessly.
     */
    fun formatHtmlReport(
        report: ServiceReport,
        context: Context? = null,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        parameters: CompanyChemicalParameters = CompanyChemicalParameters(),
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485",
        inlineCidId: String? = null
    ): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.US)
        val formattedDate = dateFormat.format(Date(report.serviceTimestamp))
        val customerGreetingName = escapeHtml(report.customerName.ifBlank { "Valued Customer" })
        val techNameUpper = escapeHtml((report.technicianName.ifBlank { "ROBERT OFFENBACKER" }).uppercase(Locale.US))
        val safeCompanyName = escapeHtml(companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val safeSenderEmail = escapeHtml(senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL })
        val safePhone = escapeHtml(companyPhone.ifBlank { "(813) 701-4485" })
        val safePhoneHref = safePhone.filter { it.isDigit() }.ifBlank { "8137014485" }
        val safeClarity = escapeHtml(report.waterClarity.ifBlank { "Crystal Clear" })
        val lsiFormatted = String.format(Locale.US, "%+.2f", computeLsi(report))

        val heroImageHtml = if (!inlineCidId.isNullOrBlank()) {
            """<img src="cid:$inlineCidId" alt="Verified Sparkling Clean Pool" width="400" style="width:100%; max-width:400px; height:auto; display:block; border:0; border-radius:10px;" />"""
        } else {
            val inlineBase64Photo = getBase64Thumbnail(context, report.photoUri)
            if (inlineBase64Photo != null) {
                """<img src="data:image/jpeg;base64,$inlineBase64Photo" alt="Verified Sparkling Clean Pool" style="width:100%; height:auto; display:block; border:0; object-fit:cover;" />"""
            } else {
                val poolPngB64 = Base64.encodeToString(getPoolProofPngBytes(), Base64.NO_WRAP)
                """<img src="data:image/png;base64,$poolPngB64" alt="Verified Sparkling Clean Water" style="width:100%; height:auto; display:block; border:0;" />"""
            }
        }

        val metricCards = buildReadingCards(report)

        // Two-column table grid of chemistry cards using email-safe inner tables & progress tables
        val readingsGridHtml = buildString {
            append("""<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" class="chem-grid">""")
            metricCards.chunked(2).forEach { pair ->
                append("<tr>")
                pair.forEachIndexed { idx, spec ->
                    val padStyle = if (idx == 0 && pair.size > 1) "padding-right:5px;" else if (idx == 1) "padding-left:5px;" else ""
                    val remainingPct = (100 - spec.fillPercent).coerceAtLeast(0)
                    append("""
                        <td width="${if (pair.size == 1) "100%" else "50%"}" valign="top" style="padding-bottom:10px; $padStyle">
                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#134C9E" style="background-color:#134C9E; background:rgba(255,255,255,0.08); border:1px solid #38BDF8; border-radius:10px;">
                                <tr>
                                    <td style="padding:10px 11px; text-align:left;">
                                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin-bottom:4px;">
                                            <tr>
                                                <td align="left" valign="middle" style="font-size:10px; font-weight:800; letter-spacing:0.6px; color:#BAE6FD;">${spec.label}</td>
                                                <td align="right" valign="middle">
                                                    <span style="display:inline-block; background-color:${spec.statusBg}; color:${spec.statusColor}; border:1px solid ${spec.statusColor}; border-radius:999px; padding:1px 6px; font-size:9px; font-weight:800; letter-spacing:0.4px;">${spec.statusLabel}</span>
                                                </td>
                                            </tr>
                                        </table>
                                        <div style="font-size:18px; font-weight:900; color:#00E5FF; letter-spacing:-0.2px; margin-bottom:6px;">${spec.displayValue}</div>
                                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#1B3C73" style="background-color:#1B3C73; border-radius:4px;">
                                            <tr>
                                                <td width="${spec.fillPercent}%" height="5" bgcolor="${spec.statusColor}" style="background-color:${spec.statusColor}; background:linear-gradient(90deg, #38BDF8 0%, ${spec.statusColor} 100%); height:5px; font-size:0; line-height:0; border-radius:4px;">&nbsp;</td>
                                                ${if (remainingPct > 0) """<td width="$remainingPct%" height="5" style="height:5px; font-size:0; line-height:0;">&nbsp;</td>""" else ""}
                                            </tr>
                                        </table>
                                    </td>
                                </tr>
                            </table>
                        </td>
                    """.trimIndent())
                }
                if (pair.size == 1) {
                    append("""<td width="50%" style="padding-bottom:10px;"></td>""")
                }
                append("</tr>")
            }
            append("</table>")
        }

        val chemicalsAddedHtml = buildString {
            val doseRows = buildList {
                if (report.muriaticAcidOz > 0) add(parameters.formatMuriaticAcid(report.muriaticAcidOz) to "Muriatic Acid")
                if (report.liquidChlorineOz > 0) add(parameters.formatLiquidChlorine(report.liquidChlorineOz) to "Liquid Chlorine")
                if (report.trichlorTabsCount > 0) add("${report.trichlorTabsCount} tabs" to "Trichlor 3\" Tabs")
                if (report.shockLbs > 0) add(parameters.formatShock(report.shockLbs) to "Cal-Hypo Shock")
                if (report.bakingSodaLbs > 0) add(parameters.formatBakingSoda(report.bakingSodaLbs) to "Baking Soda")
                if (report.saltLbs > 0) add(parameters.formatSalt(report.saltLbs) to "Solar Salt")
                if (report.algaecideOz > 0) add("${report.algaecideOz.toInt()} oz" to "Algaecide Treatment")
            }

            if (doseRows.isEmpty()) {
                append("""
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#0A4D4A" style="background-color:#0A4D4A; background:rgba(16,185,129,0.16); border:1px solid #6EE7B7; border-radius:10px;">
                        <tr><td style="padding:10px 14px; font-size:13px; color:#A7F3D0; font-weight:600; text-align:center;">&#10003; Pool chemistry balanced &mdash; no extra chemicals needed today.</td></tr>
                    </table>
                """.trimIndent())
            } else {
                append("""<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">""")
                doseRows.forEach { (qty, name) ->
                    append("""
                        <tr>
                            <td style="padding-bottom:6px;">
                                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#071B4B" style="background-color:#071B4B; background:rgba(6,21,57,0.65); border:1px solid #38BDF8; border-radius:9px;">
                                    <tr>
                                        <td style="padding:8px 12px; text-align:left;">
                                            <span style="display:inline-block; background-color:#00E5FF; color:#081B4E; font-weight:900; font-size:12px; padding:2px 9px; border-radius:999px; margin-right:8px;">${escapeHtml(qty)}</span>
                                            <span style="color:#FFFFFF; font-size:13.5px; font-weight:600;">${escapeHtml(name)}</span>
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    """.trimIndent())
                }
                append("</table>")
            }
        }

        val checklistItems = listOf(
            "Cleaned Tile",
            "Emptied Baskets",
            "Skimmed Surface",
            "Vacuumed Pool",
            "Brushed Walls &amp; Steps",
            "Balanced Chems",
            "Closed Gate Behind Me"
        )
        val checklistGridHtml = buildString {
            append("""<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">""")
            checklistItems.chunked(2).forEach { pair ->
                append("<tr>")
                pair.forEachIndexed { idx, task ->
                    val padStyle = if (idx == 0 && pair.size > 1) "padding-right:4px;" else if (idx == 1) "padding-left:4px;" else ""
                    append("""
                        <td width="50%" style="padding-bottom:6px; $padStyle">
                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#134C9E" style="background-color:#134C9E; background:rgba(255,255,255,0.10); border:1px solid #7DD3FC; border-radius:8px;">
                                <tr>
                                    <td style="padding:6px 9px; font-size:12px; font-weight:600; color:#F0F9FF; text-align:left;">
                                        <span style="color:#34D399; font-weight:900; margin-right:4px;">&#10003;</span> $task
                                    </td>
                                </tr>
                            </table>
                        </td>
                    """.trimIndent())
                }
                if (pair.size == 1) append("""<td width="50%" style="padding-bottom:6px;"></td>""")
                append("</tr>")
            }
            append("</table>")
        }

        val addressParts = report.address.split(",").map { it.trim() }
        val streetAddress = escapeHtml(addressParts.firstOrNull() ?: report.address)
        val cityStateZip = escapeHtml(if (addressParts.size > 1) addressParts.drop(1).joinToString(", ") else "")

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>Your Pool Is Now Sparkling Clean! - $safeCompanyName</title>
            <style>
                body { margin: 0; padding: 12px; background-color: #091124; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #FFFFFF; }
                @media only screen and (max-width: 480px) {
                    body { padding: 6px !important; }
                    .hero-title { font-size: 21px !important; }
                }
            </style>
        </head>
        <body style="margin:0; padding:12px; background-color:#091124; font-family:-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color:#FFFFFF;">
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#091124" style="background-color:#091124;">
                <tr>
                    <td align="center" style="padding:8px 4px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#131B2E" style="max-width:480px; width:100%; margin:0 auto; background-color:#131B2E; border-radius:16px; overflow:hidden; border:1px solid #233356;">

                            <!-- SECTION 1: TOP NAVY HERO BANNER -->
                            <tr>
                                <td align="center" bgcolor="#0B2257" style="background-color:#0B2257; background:linear-gradient(155deg, #061539 0%, #0E2356 58%, #132F70 100%); padding:24px 20px 20px 20px; text-align:center;">
                                    <div style="display:inline-block; background-color:#0C3559; background:rgba(0,229,255,0.14); border:1px solid #00E5FF; color:#7DD3FC; border-radius:999px; padding:3px 12px; font-size:10px; font-weight:800; letter-spacing:1.4px; text-transform:uppercase; margin-bottom:10px;">
                                        VERIFIED WEEKLY SERVICE REPORT
                                    </div>
                                    <h1 class="hero-title" style="margin:0 0 14px 0; font-size:23px; font-weight:900; color:#FFFFFF; line-height:1.22;">
                                        Your Pool Is Now<br>Sparkling Clean!
                                    </h1>

                                    <div style="margin:0 auto 14px auto; text-align:center;">
                                        <span style="display:inline-block; background-color:#163063; border:1px solid #7DD3FC; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:700; color:#E0F2FE;">Clarity: <strong style="color:#6EE7B7;">$safeClarity</strong></span>
                                        <span style="display:inline-block; background-color:#163063; border:1px solid #7DD3FC; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:700; color:#E0F2FE;">Filter: <strong style="color:#7DD3FC;">${report.filterPressurePsi} PSI</strong></span>
                                        <span style="display:inline-block; background-color:#163063; border:1px solid #7DD3FC; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:700; color:#E0F2FE;">LSI: <strong style="color:#FDE68A;">$lsiFormatted</strong></span>
                                    </div>

                                    <div style="margin:0 auto 16px auto; width:100%; max-width:400px; overflow:hidden; border-radius:12px; border:2px solid #38BDF8; background-color:#07132D;">
                                        $heroImageHtml
                                    </div>

                                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#11295B" style="background-color:#11295B; background:rgba(255,255,255,0.06); border-radius:10px; border:1px solid #2A437A;">
                                        <tr>
                                            <td style="text-align:left; padding:10px 12px; font-size:14px; color:#E2E8F0; line-height:1.55;">
                                                <div>Hi <strong style="color:#FFFFFF;">$customerGreetingName</strong>,</div>
                                                <div style="margin-top:8px;">Thanks for trusting us to keep your pool crystal clear and swim-ready!</div>
                                                <div style="margin-top:8px; font-weight:700; color:#7DD3FC;">$safeCompanyName</div>
                                            </td>
                                        </tr>
                                    </table>
                                </td>
                            </tr>

                            <!-- DOWNWARD ACCENT STRIPE -->
                            <tr>
                                <td align="center" bgcolor="#0284C7" style="background-color:#0284C7; padding:0; line-height:0; font-size:0;">
                                    <div style="width:0; height:0; margin:0 auto; border-left:14px solid transparent; border-right:14px solid transparent; border-top:12px solid #132F70;"></div>
                                </td>
                            </tr>

                            <!-- SECTION 2: BRIGHT CYAN DISPATCH SUMMARY -->
                            <tr>
                                <td align="center" bgcolor="#00A3E0" style="background-color:#00A3E0; background:linear-gradient(135deg, #0284C7 0%, #00A3E0 55%, #0EA5E9 100%); padding:14px 20px 22px 20px; text-align:center; color:#FFFFFF;">
                                    <div style="margin-bottom:4px; font-size:13px; font-weight:800; letter-spacing:0.8px; color:#FFFFFF;">
                                        DATE OF <span style="background-color:#F5BD02; color:#081B4E; padding:2px 8px; font-size:12px; font-weight:900; border-radius:999px; display:inline-block;">SERVICE</span>
                                    </div>
                                    <div style="font-size:14px; font-weight:600; margin-bottom:14px; color:#FFFFFF;">
                                        $formattedDate
                                    </div>

                                    <div style="margin-bottom:4px; font-size:12px; font-weight:800; letter-spacing:1px; color:#E0F2FE;">
                                        LOCATION
                                    </div>
                                    <div style="font-size:13.5px; font-weight:600; line-height:1.4; margin-bottom:14px; color:#FFFFFF;">
                                        $streetAddress${if (cityStateZip.isNotBlank()) "<br>$cityStateZip" else ""}
                                    </div>

                                    <div style="margin-bottom:4px; font-size:12px; font-weight:800; letter-spacing:1px; color:#E0F2FE;">
                                        SERVICED BY
                                    </div>
                                    <div style="display:inline-block; background-color:#065A9E; background:rgba(8,27,78,0.28); border:1px solid #BAE6FD; border-radius:999px; padding:4px 14px; font-size:13px; font-weight:900; color:#FFFFFF; letter-spacing:0.6px;">
                                        $techNameUpper
                                    </div>
                                </td>
                            </tr>

                            <!-- DOWNWARD ACCENT STRIPE -->
                            <tr>
                                <td align="center" bgcolor="#0840A5" style="background-color:#0840A5; padding:0; line-height:0; font-size:0;">
                                    <div style="width:0; height:0; margin:0 auto; border-left:14px solid transparent; border-right:14px solid transparent; border-top:12px solid #0EA5E9;"></div>
                                </td>
                            </tr>

                            <!-- SECTION 3: DEEP ROYAL BLUE TELEMETRY & CHEMISTRY -->
                            <tr>
                                <td align="center" bgcolor="#0840A5" style="background-color:#0840A5; background:linear-gradient(180deg, #0840A5 0%, #062F7D 100%); padding:16px 18px 28px 18px; text-align:center; color:#FFFFFF;">
                                    <div style="margin-bottom:14px; font-size:19px; font-weight:900; letter-spacing:0.8px; color:#FFFFFF;">
                                        POOL <span style="background-color:#F5BD02; color:#081B4E; padding:2px 9px; font-size:17px; font-weight:900; border-radius:6px; display:inline-block;">SERVICE</span> INFO
                                    </div>

                                    <div style="font-size:12px; font-weight:900; letter-spacing:1.5px; color:#BAE6FD; text-transform:uppercase; margin:16px 0 10px 0;">READINGS &amp; BALANCE</div>
                                    $readingsGridHtml

                                    <div style="font-size:12px; font-weight:900; letter-spacing:1.5px; color:#BAE6FD; text-transform:uppercase; margin:16px 0 10px 0;">CHEMICALS ADDED</div>
                                    <div style="margin-bottom:16px;">
                                        $chemicalsAddedHtml
                                    </div>

                                    <div style="font-size:12px; font-weight:900; letter-spacing:1.5px; color:#BAE6FD; text-transform:uppercase; margin:16px 0 10px 0;">SERVICES PERFORMED</div>
                                    $checklistGridHtml

                                    ${if (report.technicianNotes.isNotBlank()) """
                                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#0A3A8C" style="margin-top:14px; background-color:#0A3A8C; border:1px solid #38BDF8; border-left:4px solid #00E5FF; border-radius:8px;">
                                        <tr>
                                            <td style="padding:10px 12px; font-size:12.5px; text-align:left; color:#E0F2FE; line-height:1.5;">
                                                <strong style="color:#00E5FF;">Technician Note:</strong> ${escapeHtml(report.technicianNotes).replace("\n", "<br>")}
                                            </td>
                                        </tr>
                                    </table>
                                    """ else ""}
                                </td>
                            </tr>

                            <!-- SECTION 4: DARK EXECUTIVE FOOTER -->
                            <tr>
                                <td align="center" bgcolor="#111827" style="background-color:#111827; padding:22px 20px 24px 20px; text-align:center; color:#CBD5E1; border-top:1px solid #1E3A5F;">
                                    <div style="margin-bottom:14px;">
                                        <div style="display:inline-block; background-color:#00A3E0; background:linear-gradient(135deg, #0284C7 0%, #00A3E0 50%, #38BDF8 100%); border-radius:10px; padding:9px 18px; text-align:center; border:1px solid #7DD3FC;">
                                            <div style="font-weight:900; font-size:13px; color:#081B4E; letter-spacing:0.6px;">RAINBOW POOLS</div>
                                            <div style="font-weight:800; font-size:9px; color:#081B4E; letter-spacing:1.2px;">UNLIMITED LLC</div>
                                            <div style="font-weight:900; font-size:12px; color:#FFFFFF; margin-top:2px;">$safePhone</div>
                                        </div>
                                    </div>

                                    <div style="font-size:14px; font-weight:bold; color:#FFFFFF; margin-bottom:3px;">
                                        $safeCompanyName
                                    </div>
                                    <div style="font-size:13px; color:#94A3B8; line-height:1.4; margin-bottom:10px;">
                                        5350 Bogdonoff Drive<br>Seffner FL 33584
                                    </div>

                                    <div style="font-size:13px; margin-bottom:4px;">
                                        <a href="tel:$safePhoneHref" style="color:#38BDF8; text-decoration:none; font-weight:600;">$safePhone</a>
                                        &nbsp;&#8226;&nbsp;
                                        <a href="mailto:$safeSenderEmail" style="color:#38BDF8; text-decoration:none; font-weight:600;">$safeSenderEmail</a>
                                    </div>
                                    <div style="font-size:12.5px; margin-bottom:18px;">
                                        <a href="https://rainbowpoolsunlimited.business.site" style="color:#7DD3FC; text-decoration:underline;">rainbowpoolsunlimited.business.site</a>
                                    </div>

                                    <div style="margin-top:14px; border-top:1px solid #1E293B; padding-top:16px;">
                                        <div style="font-size:12.5px; color:#E2E8F0; margin-bottom:10px; font-weight:600;">
                                            ---Don&#39;t forget to give us a Review on Google!---
                                        </div>
                                        <div>
                                            <a href="https://g.page/r/Cfe3JIYIEGCsEB0/review" style="display:inline-block; background-color:#F5BD02; background:linear-gradient(135deg, #F5BD02 0%, #F59E0B 100%); color:#081B4E; text-decoration:none; font-weight:900; font-size:13px; padding:10px 20px; border-radius:999px; margin-bottom:8px;">&#9733; Leave a 5-Star Google Review</a>
                                        </div>
                                        <div style="font-size:11px; margin-top:4px;">
                                            <a href="https://g.page/r/Cfe3JIYIEGCsEB0/review" style="color:#38BDF8; text-decoration:underline; word-break:break-all;">https://g.page/r/Cfe3JIYIEGCsEB0/review</a>
                                        </div>
                                    </div>
                                </td>
                            </tr>
                        </table>
                    </td>
                </tr>
            </table>
        </body>
        </html>
        """.trimIndent()
    }

    /**
     * Generates a matching 4-tier Rainbow Pools HTML Invoice email so billing messages share the
     * exact same executive visual branding as service reports.
     */
    fun formatHtmlInvoice(
        invoice: Invoice,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485"
    ): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.US)
        val formattedDate = dateFormat.format(Date(invoice.issueDate))
        val safeName = escapeHtml(invoice.customerName.ifBlank { "Valued Customer" })
        val safeCompany = escapeHtml(companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val safeSenderEmail = escapeHtml(senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL })
        val safePhone = escapeHtml(companyPhone.ifBlank { "(813) 701-4485" })
        val safeDesc = escapeHtml(invoice.description.ifBlank { "Regular Pool Maintenance & Chemical Service" })
        val formattedAmount = String.format(Locale.US, "$%,.2f", invoice.amount)
        val isPaid = invoice.status.equals("PAID", ignoreCase = true)
        val statusBadgeColor = if (isPaid) "#6EE7B7" else "#FDE68A"
        val statusBgColor = if (isPaid) "#0C3B3A" else "#3E2E14"
        val payUrl = escapeHtml(invoice.stripeCheckoutUrl.ifBlank { "https://checkout.stripe.com/" })

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>Invoice ${escapeHtml(invoice.invoiceNumber)} - $safeCompany</title>
        </head>
        <body style="margin:0; padding:12px; background-color:#091124; font-family:-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color:#FFFFFF;">
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#091124">
                <tr>
                    <td align="center" style="padding:8px 4px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#131B2E" style="max-width:480px; width:100%; margin:0 auto; background-color:#131B2E; border-radius:16px; overflow:hidden; border:1px solid #233356;">
                            <tr>
                                <td align="center" bgcolor="#0B2257" style="background-color:#0B2257; background:linear-gradient(155deg, #061539 0%, #0E2356 58%, #132F70 100%); padding:24px 20px; text-align:center;">
                                    <div style="display:inline-block; background-color:#0C3559; border:1px solid #00E5FF; color:#7DD3FC; border-radius:999px; padding:3px 12px; font-size:10px; font-weight:800; letter-spacing:1.4px; text-transform:uppercase; margin-bottom:10px;">
                                        INVOICE ${escapeHtml(invoice.invoiceNumber)}
                                    </div>
                                    <h1 style="margin:0 0 8px 0; font-size:28px; font-weight:900; color:#00E5FF;">$formattedAmount</h1>
                                    <div style="display:inline-block; background-color:$statusBgColor; color:$statusBadgeColor; border:1px solid $statusBadgeColor; border-radius:999px; padding:3px 12px; font-size:11px; font-weight:800; margin-bottom:14px;">
                                        ${escapeHtml(invoice.status)}
                                    </div>
                                    <div style="text-align:left; background-color:#11295B; border:1px solid #2A437A; border-radius:10px; padding:12px; font-size:14px; color:#E2E8F0; line-height:1.5;">
                                        <div>Hi <strong style="color:#FFFFFF;">$safeName</strong>,</div>
                                        <div style="margin-top:6px;">$safeDesc</div>
                                        <div style="margin-top:6px; font-size:12px; color:#7DD3FC;">Issued: $formattedDate</div>
                                    </div>
                                </td>
                            </tr>
                            <tr>
                                <td align="center" bgcolor="#0840A5" style="background-color:#0840A5; background:linear-gradient(180deg, #0284C7 0%, #0840A5 100%); padding:20px; text-align:center;">
                                    ${if (!isPaid) """
                                    <a href="$payUrl" style="display:inline-block; background-color:#F5BD02; color:#081B4E; text-decoration:none; font-weight:900; font-size:14px; padding:12px 24px; border-radius:999px;">Pay Securely Online &rarr;</a>
                                    <div style="font-size:11.5px; color:#E0F2FE; margin-top:8px;">Apple Pay, Google Pay &amp; All Major Cards Accepted</div>
                                    """ else """
                                    <div style="font-size:14px; font-weight:800; color:#6EE7B7;">&#10003; Thank you! This invoice is paid in full (${escapeHtml(invoice.paymentMethod.ifBlank { "Paid" })}).</div>
                                    """}
                                </td>
                            </tr>
                            <tr>
                                <td align="center" bgcolor="#111827" style="background-color:#111827; padding:20px; text-align:center; color:#CBD5E1;">
                                    <div style="font-size:14px; font-weight:bold; color:#FFFFFF;">$safeCompany</div>
                                    <div style="font-size:12.5px; color:#94A3B8; margin:4px 0 8px 0;">5350 Bogdonoff Drive &#8226; Seffner FL 33584</div>
                                    <div style="font-size:12.5px;">
                                        <a href="tel:${safePhone.filter { it.isDigit() }}" style="color:#38BDF8; text-decoration:none;">$safePhone</a>
                                        &nbsp;&#8226;&nbsp;
                                        <a href="mailto:$safeSenderEmail" style="color:#38BDF8; text-decoration:none;">$safeSenderEmail</a>
                                    </div>
                                </td>
                            </tr>
                        </table>
                    </td>
                </tr>
            </table>
        </body>
        </html>
        """.trimIndent()
    }

    fun formatInvoiceText(
        invoice: Invoice,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL
    ): String = buildString {
        appendLine("Hello ${invoice.customerName},")
        appendLine()
        appendLine("Invoice: ${invoice.invoiceNumber}")
        appendLine("Service: ${invoice.description}")
        appendLine("Amount: $${"%.2f".format(Locale.US, invoice.amount)} (${invoice.status})")
        if (!invoice.status.equals("PAID", ignoreCase = true)) {
            appendLine("Pay securely online: ${invoice.stripeCheckoutUrl}")
        }
        appendLine()
        appendLine("$companyName | $senderEmail")
    }

    /**
     * Generate crisp plain text version matching the exact report structure.
     */
    fun formatReportText(
        report: ServiceReport,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        parameters: CompanyChemicalParameters = CompanyChemicalParameters(),
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485"
    ): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.US)
        val formattedDate = dateFormat.format(Date(report.serviceTimestamp))
        val customerGreetingName = report.customerName.ifBlank { "Valued Customer" }
        val techNameUpper = (report.technicianName.ifBlank { "ROBERT OFFENBACKER" }).uppercase(Locale.US)
        val resolvedCompany = companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val resolvedEmail = senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL }
        val resolvedPhone = companyPhone.ifBlank { "(813) 701-4485" }

        return buildString {
            appendLine("══════════════════════════════════════════════════")
            appendLine("       YOUR POOL IS NOW SPARKLING CLEAN!          ")
            appendLine("══════════════════════════════════════════════════")
            appendLine()
            appendLine("Hi $customerGreetingName,")
            appendLine()
            appendLine("Thanks for choosing us to keep your pool looking great!")
            appendLine()
            appendLine(resolvedCompany)
            appendLine()
            appendLine("──────────────────────────────────────────────────")
            appendLine("DATE OF SERVICE")
            appendLine(formattedDate)
            appendLine()
            appendLine("LOCATION")
            appendLine(report.address)
            appendLine()
            appendLine("SERVICED BY")
            appendLine(techNameUpper)
            appendLine("──────────────────────────────────────────────────")
            appendLine("POOL SERVICE INFO")
            appendLine()
            appendLine("READINGS")
            val tc = if (report.totalChlorine > 0) report.totalChlorine else report.freeChlorine
            appendLine("${report.freeChlorine} ppm free chlorine")
            appendLine("$tc ppm total chlorine")
            appendLine("${report.pH} pH")
            appendLine("${report.totalAlkalinity} ppm total alkalinity")
            if (report.saltPpm > 0) {
                appendLine("${report.saltPpm} ppm salt")
            }
            if (report.cyanuricAcid > 0) {
                appendLine("${report.cyanuricAcid} ppm cya stabilizer")
            }
            appendLine()
            appendLine("CHEMICALS ADDED")
            var anyAdded = false
            if (report.muriaticAcidOz > 0) {
                appendLine("${parameters.formatMuriaticAcid(report.muriaticAcidOz)} muriatic acid")
                anyAdded = true
            }
            if (report.liquidChlorineOz > 0) {
                appendLine("${parameters.formatLiquidChlorine(report.liquidChlorineOz)} liquid chlorine")
                anyAdded = true
            }
            if (report.trichlorTabsCount > 0) {
                appendLine("${report.trichlorTabsCount} tabs trichlor 3\" tabs")
                anyAdded = true
            }
            if (report.shockLbs > 0) {
                appendLine("${parameters.formatShock(report.shockLbs)} cal-hypo shock")
                anyAdded = true
            }
            if (report.bakingSodaLbs > 0) {
                appendLine("${parameters.formatBakingSoda(report.bakingSodaLbs)} baking soda")
                anyAdded = true
            }
            if (report.saltLbs > 0) {
                appendLine("${parameters.formatSalt(report.saltLbs)} solar salt")
                anyAdded = true
            }
            if (report.algaecideOz > 0) {
                appendLine("${report.algaecideOz.toInt()} oz algaecide treatment")
                anyAdded = true
            }
            if (!anyAdded) {
                appendLine("Pool chemistry balanced. No chemicals needed today.")
            }
            appendLine()
            appendLine("SERVICES PERFORMED")
            appendLine("✓ Cleaned Tile")
            appendLine("✓ Emptied Baskets")
            appendLine("✓ Skimmed Surface")
            appendLine("✓ Vacuumed")
            appendLine("✓ Brushed Pool Surface")
            appendLine("✓ Balanced Chems")
            appendLine("✓ Closed Gate Behind Me")
            if (report.technicianNotes.isNotBlank()) {
                appendLine()
                appendLine("Technician Notes: ${report.technicianNotes}")
            }
            appendLine()
            appendLine("──────────────────────────────────────────────────")
            appendLine(resolvedCompany)
            appendLine("5350 Bogdonoff Drive")
            appendLine("Seffner FL 33584")
            appendLine()
            appendLine(resolvedPhone)
            appendLine(resolvedEmail)
            appendLine("rainbowpoolsunlimited.business.site")
            appendLine()
            appendLine("---Don't forget to give us a Review on Google!---")
            appendLine("https://g.page/r/Cfe3JIYIEGCsEB0/review")
            appendLine("══════════════════════════════════════════════════")
        }
    }

    fun copyUriToInternalStorage(context: Context, sourceUri: Uri): Uri {
        return try {
            val photosDir = File(context.filesDir, "photos")
            if (!photosDir.exists()) photosDir.mkdirs()
            val file = File(photosDir, "pool_service_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            sourceUri
        }
    }

    fun saveBitmapToInternalStorage(context: Context, bitmap: Bitmap): Uri {
        val photosDir = File(context.filesDir, "photos")
        if (!photosDir.exists()) photosDir.mkdirs()
        val file = File(photosDir, "pool_service_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Fallback Android share-sheet dispatcher when direct SMTP credentials aren't configured yet.
     */
    fun shareReport(
        context: Context,
        report: ServiceReport,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        customerEmail: String = "",
        parameters: CompanyChemicalParameters = CompanyChemicalParameters(),
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485"
    ) {
        try {
            val shareText = formatReportText(report, companyName, parameters, senderEmail, companyPhone)
            val shareHtml = formatHtmlReport(report, context, companyName, parameters, senderEmail, companyPhone)
            val subject = "Your Pool Is Now Sparkling Clean! - Rainbow Pools Service Report"

            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                if (customerEmail.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(customerEmail))
                }
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText)
                putExtra(Intent.EXTRA_HTML_TEXT, shareHtml)

                if (report.photoUri.isNotBlank()) {
                    try {
                        val parsedUri = Uri.parse(report.photoUri)
                        val safeFileProviderUri = if (parsedUri.scheme == "content" && parsedUri.authority == "${context.packageName}.fileprovider") {
                            parsedUri
                        } else {
                            copyUriToInternalStorage(context, parsedUri)
                        }
                        putExtra(Intent.EXTRA_STREAM, safeFileProviderUri)
                        clipData = android.content.ClipData.newRawUri("Service Photo Proof", safeFileProviderUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        type = "image/jpeg"
                    } catch (e: Exception) {
                        type = "text/html"
                    }
                } else {
                    type = "text/html"
                }
            }

            val chooser = Intent.createChooser(sendIntent, "Send Professional Service Report")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open email client: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG).show()
        }
    }
}
