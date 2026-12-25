package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.CompanyBranding
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.TenantConstants
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportShareHelper {

    const val POOL_PROOF_CID = "pool_proof_graphic"
    const val COMPANY_LOGO_CID = "company_brand_logo"
    private val RASTER_DATA_IMAGE_REGEX = Regex(
        "^data:image/(png|jpe?g|webp|gif);base64,[A-Za-z0-9+/=\\s]+$",
        RegexOption.IGNORE_CASE
    )
    private val SAFE_CID_REGEX = Regex("[^A-Za-z0-9._-]")

    @Volatile
    private var cachedPoolProofPngBytes: ByteArray? = null

    private val SAFE_HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

    fun sanitizeRasterDataImageUri(raw: String?): String? {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return null
        return if (RASTER_DATA_IMAGE_REGEX.matches(candidate)) candidate else null
    }

    /**
     * Strictly allows only HTTPS image URLs or raster base64 data URIs (PNG/JPEG/WebP/GIF)
     * for outbound email brand logos, blocking javascript:, file:, and SVG XSS payloads.
     */
    fun sanitizeBrandLogoUrl(raw: String?): String? {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty() || candidate.length > 180_000) return null
        val lower = candidate.lowercase(Locale.US)
        if (lower.startsWith("https://") && !lower.contains(".svg") && !lower.contains("javascript:")) {
            return candidate
        }
        return sanitizeRasterDataImageUri(candidate)
    }

    fun sanitizeHexColor(raw: String?, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        return if (SAFE_HEX_COLOR_REGEX.matches(candidate)) candidate.uppercase(Locale.US) else fallback
    }

    @Volatile
    private var cachedFoundingLogoJpegBytes: ByteArray? = null

    @Volatile
    private var cachedFoundingLogoDataUri: String? = null

    /**
     * Loads and caches compact JPEG bytes of the bundled Rainbow Pools company logo
     * so emails (via MIME CID attachment), LAN web previews, and PDFs all display the real company logo.
     */
    fun getFoundingLogoJpegBytes(context: Context?): ByteArray? {
        cachedFoundingLogoJpegBytes?.let { return it }
        if (context == null) return null
        return runCatching {
            val rawBmp = BitmapFactory.decodeResource(
                context.resources,
                com.example.R.drawable.rainbow_pools_app_icon
            ) ?: BitmapFactory.decodeResource(
                context.resources,
                com.example.R.drawable.rainbow_pools_brand_logo_1794217019344
            ) ?: return null
            val maxDim = 220
            val scale = minOf(1f, maxDim.toFloat() / maxOf(rawBmp.width, rawBmp.height).coerceAtLeast(1))
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    rawBmp,
                    (rawBmp.width * scale).toInt().coerceAtLeast(1),
                    (rawBmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                rawBmp
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
            if (scaled !== rawBmp) scaled.recycle()
            rawBmp.recycle()
            val bytes = out.toByteArray()
            if (bytes.isNotEmpty()) {
                cachedFoundingLogoJpegBytes = bytes
                bytes
            } else null
        }.getOrNull()
    }

    /**
     * Loads and caches a compact JPEG data URI of the bundled Rainbow Pools company logo
     * so printed/saved PDFs and emails automatically display the founding company's real logo
     * when no custom white-label logo URL has been uploaded.
     */
    private fun resolveBundledFoundingLogoDataUri(context: Context?): String? {
        cachedFoundingLogoDataUri?.let { return it }
        val bytes = getFoundingLogoJpegBytes(context) ?: return null
        val uri = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        cachedFoundingLogoDataUri = uri
        return uri
    }

    private fun computeCompanyInitials(companyName: String): String {
        val words = companyName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            words.isNotEmpty() -> words[0].take(2).uppercase(Locale.US)
            else -> "RP"
        }
    }

    /**
     * Renders a print-safe company branding block (custom logo, bundled founding logo, or monogram emblem
     * plus company name) at the top of every exported/printed HTML report and invoice.
     */
    fun buildBrandHeaderHtml(
        context: Context?,
        branding: CompanyBranding,
        effectiveCompanyName: String,
        primaryHex: String,
        accentHex: String
    ): String {
        val safeName = escapeHtml(effectiveCompanyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val isFoundingBrand = effectiveCompanyName.equals(TenantConstants.FOUNDING_COMPANY_NAME, ignoreCase = true) ||
            effectiveCompanyName.startsWith("Rainbow Pools", ignoreCase = true)
        val logoSrc = sanitizeBrandLogoUrl(branding.logoUrl)
            ?: if (isFoundingBrand) resolveBundledFoundingLogoDataUri(context) else null

        val safeTagline = branding.tagline.trim().takeIf { it.isNotEmpty() }?.let { escapeHtml(it) }
        val safeLicense = branding.licenseNumber.trim().takeIf { it.isNotEmpty() }?.let { escapeHtml(it) }
        val taglineHtml = safeTagline?.let {
            """<div style="margin-top:3px; font-size:11px; font-weight:600; letter-spacing:0.3px; color:#BAE6FD;">$it</div>"""
        }.orEmpty()
        val licenseHtml = safeLicense?.let {
            """<div style="margin-top:5px;"><span style="display:inline-block; background-color:rgba(255,255,255,0.12); border:1px solid $accentHex; color:#FFFFFF; border-radius:999px; padding:2px 9px; font-size:9.5px; font-weight:800; letter-spacing:0.6px; text-transform:uppercase;">LIC #$it</span></div>"""
        }.orEmpty()

        return if (logoSrc != null) {
            """
            <div style="margin-bottom:12px;">
                <img src="${escapeHtml(logoSrc)}" alt="$safeName Logo" style="max-height:60px; max-width:190px; width:auto; height:auto; border-radius:14px; border:1.5px solid rgba(255,255,255,0.35); background-color:#081D38; padding:2px;" />
                <div style="margin-top:7px; font-size:14px; font-weight:900; letter-spacing:0.7px; color:#FFFFFF; text-transform:uppercase;">$safeName</div>
                $taglineHtml
                $licenseHtml
            </div>
            """.trimIndent()
        } else {
            val initials = escapeHtml(computeCompanyInitials(effectiveCompanyName))
            """
            <div style="margin-bottom:12px;">
                <div style="display:inline-block; width:46px; height:46px; line-height:46px; border-radius:13px; background-color:$primaryHex; border:2px solid $accentHex; color:#FFFFFF; font-size:16px; font-weight:900; letter-spacing:1px; text-align:center;">$initials</div>
                <div style="margin-top:7px; font-size:14px; font-weight:900; letter-spacing:0.7px; color:#FFFFFF; text-transform:uppercase;">$safeName</div>
                $taglineHtml
                $licenseHtml
            </div>
            """.trimIndent()
        }
    }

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
        cachedPoolProofPngBytes?.let { return it }
        synchronized(this) {
            cachedPoolProofPngBytes?.let { return it }
            val bmp = createPoolProofBitmap()
            val generated = ByteArrayOutputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                bmp.recycle()
                out.toByteArray()
            }
            cachedPoolProofPngBytes = generated
            return generated
        }
    }

    private fun readBytesWithLimit(input: InputStream, maxBytes: Int = 6 * 1024 * 1024): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun readPhotoSourceBytes(context: Context, rawPhotoRef: String): ByteArray? {
        val ref = rawPhotoRef.trim()
        if (ref.isEmpty()) return null
        val lower = ref.lowercase(Locale.US)
        return when {
            lower.startsWith("data:image/") -> {
                val commaIdx = ref.indexOf(',')
                if (commaIdx <= 0) return null
                val b64Part = ref.substring(commaIdx + 1).replace("\\s+".toRegex(), "")
                runCatching { Base64.decode(b64Part, Base64.DEFAULT) }.getOrNull()
            }
            lower.startsWith("https://") -> {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(ref).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        instanceFollowRedirects = false
                        requestMethod = "GET"
                    }
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { readBytesWithLimit(it) }
                    } else null
                } catch (_: Exception) {
                    null
                } finally {
                    conn?.disconnect()
                }
            }
            lower.startsWith("file://") -> {
                val path = Uri.parse(ref).path ?: return null
                val file = File(path)
                if (file.isFile && file.canRead() && file.length() in 1L..(12L * 1024L * 1024L)) {
                    runCatching { FileInputStream(file).use { readBytesWithLimit(it, 12 * 1024 * 1024) } }.getOrNull()
                } else null
            }
            ref.startsWith("/") -> {
                val file = File(ref)
                if (file.isFile && file.canRead() && file.length() in 1L..(12L * 1024L * 1024L)) {
                    runCatching { FileInputStream(file).use { readBytesWithLimit(it, 12 * 1024 * 1024) } }.getOrNull()
                } else null
            }
            lower.startsWith("content://") -> {
                runCatching {
                    val uri = Uri.parse(ref)
                    context.contentResolver.openInputStream(uri)?.use { readBytesWithLimit(it, 12 * 1024 * 1024) }
                }.getOrNull()
            }
            else -> {
                runCatching {
                    val uri = Uri.parse(ref)
                    context.contentResolver.openInputStream(uri)?.use { readBytesWithLimit(it, 12 * 1024 * 1024) }
                }.getOrNull()
            }
        }
    }

    private fun applyExifRotation(bitmap: Bitmap, sourceBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(sourceBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    private fun decodeDownsampledBitmap(context: Context, photoUriString: String, maxDim: Int): Bitmap? {
        val rawBytes = readPhotoSourceBytes(context, photoUriString) ?: return null
        if (rawBytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        var sampleSize = 1
        val outW = bounds.outWidth
        val outH = bounds.outHeight
        if (outW > 0 && outH > 0) {
            var halfW = outW / 2
            var halfH = outH / 2
            while (halfW / sampleSize >= maxDim && halfH / sampleSize >= maxDim) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
        return applyExifRotation(decoded, rawBytes)
    }

    /**
     * Loads and scales a real captured service photo into crisp JPEG bytes for MIME CID embedding
     * (maxWidth = 840px for direct SMTP dispatch) or smaller preview thumbnail (maxWidth = 420px).
     */
    fun getPhotoJpegBytes(context: Context?, photoUriString: String?, maxWidth: Int = 840, quality: Int = 82): ByteArray? {
        if (context == null || photoUriString.isNullOrBlank()) return null
        return try {
            val originalBitmap = decodeDownsampledBitmap(context, photoUriString, maxWidth) ?: return null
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
        } catch (e: Exception) {
            Log.w("ReportShareHelper", "Failed to decode report photo: ${e.message}")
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
        if (photoBytes == null && report.photoUri.isNotBlank()) {
            Log.w(
                "ReportShareHelper",
                "Report ${report.id} had photoUri (${report.photoUri.take(64)}) but photo could not be decoded — falling back to illustrated banner."
            )
        }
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
        inlineCidId: String? = null,
        branding: CompanyBranding = CompanyBranding()
    ): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.US)
        val formattedDate = dateFormat.format(Date(report.serviceTimestamp))
        val customerGreetingName = escapeHtml(report.customerName.ifBlank { "Valued Customer" })
        val techNameUpper = escapeHtml((report.technicianName.ifBlank { "ROBERT OFFENBACKER" }).uppercase(Locale.US))
        val resolvedBrandName = branding.companyName.ifBlank { companyName }.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val isFoundingBrand = resolvedBrandName.equals(TenantConstants.FOUNDING_COMPANY_NAME, ignoreCase = true) ||
            resolvedBrandName.startsWith("Rainbow Pools", ignoreCase = true)
        val effectiveCompanyName = if (companyName != EmailConfig.DEFAULT_SENDER_NAME && branding.companyName == TenantConstants.FOUNDING_COMPANY_NAME) {
            companyName
        } else {
            resolvedBrandName
        }
        val safeCompanyName = escapeHtml(effectiveCompanyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val safeCompanyUpper = escapeHtml(effectiveCompanyName.uppercase(Locale.US))
        val safeSenderEmail = escapeHtml(branding.supportEmail.ifBlank { senderEmail }.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL })
        val safePhone = escapeHtml(branding.supportPhone.ifBlank { companyPhone }.ifBlank { "(813) 701-4485" })
        val safePhoneHref = safePhone.filter { it.isDigit() }.ifBlank { "8137014485" }
        val safeClarity = escapeHtml(report.waterClarity.ifBlank { "Crystal Clear" })
        val lsiFormatted = String.format(Locale.US, "%+.2f", computeLsi(report))
        val primaryHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.primaryColorHex, "#0284C7") else "#0284C7"
        val secondaryHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.secondaryColorHex, "#0B2257") else "#0B2257"
        val accentHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.accentColorHex, "#F5BD02") else "#F5BD02"
        val brandLogoHtml = buildBrandHeaderHtml(
            context = context,
            branding = branding,
            effectiveCompanyName = effectiveCompanyName,
            primaryHex = primaryHex,
            accentHex = accentHex
        )

        val heroImageHtml = if (!inlineCidId.isNullOrBlank()) {
            val safeCid = inlineCidId.replace(SAFE_CID_REGEX, "").ifBlank { POOL_PROOF_CID }
            """<img src="cid:$safeCid" alt="Verified Sparkling Clean Pool" width="400" style="width:100%; max-width:400px; height:auto; display:block; border:0; border-radius:10px;" />"""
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
                * { -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { margin: 0; padding: 12px; background-color: #091124; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #FFFFFF; }
                @page { margin: 0.35in; }
                @media print {
                    body { padding: 0 !important; background-color: #091124 !important; }
                }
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
                                <td align="center" bgcolor="$secondaryHex" style="background-color:$secondaryHex; background:linear-gradient(155deg, #061539 0%, $secondaryHex 58%, $primaryHex 100%); padding:24px 20px 20px 20px; text-align:center;">
                                    $brandLogoHtml
                                    <div style="display:inline-block; background-color:#0C3559; background:rgba(0,229,255,0.14); border:1px solid #00E5FF; color:#7DD3FC; border-radius:999px; padding:3px 12px; font-size:10px; font-weight:800; letter-spacing:1.4px; text-transform:uppercase; margin-bottom:10px;">
                                        VERIFIED WEEKLY SERVICE REPORT
                                    </div>
                                    <h1 class="hero-title" style="margin:0 0 14px 0; font-size:23px; font-weight:900; color:#FFFFFF; line-height:1.22;">
                                        Your Pool Is Now<br>Sparkling Clean!
                                    </h1>

                                    <div style="margin:0 auto 14px auto; text-align:center;">
                                        ${if (report.bodyOfWaterName.isNotBlank()) """<span style="display:inline-block; background-color:#0F3B5C; border:1px solid #38BDF8; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:800; color:#E0F2FE;">Body: <strong style="color:#FFFFFF;">${escapeHtml(report.bodyOfWaterName)}</strong></span>""" else ""}
                                        <span style="display:inline-block; background-color:#163063; border:1px solid #7DD3FC; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:700; color:#E0F2FE;">Clarity: <strong style="color:#6EE7B7;">$safeClarity</strong></span>
                                        ${if (report.flowRateGpm > 0.0) """<span style="display:inline-block; background-color:#163063; border:1px solid #7DD3FC; border-radius:999px; padding:4px 10px; margin:3px; font-size:11px; font-weight:700; color:#E0F2FE;">Flow: <strong style="color:#34D399;">${report.flowRateGpm.toInt()} GPM</strong></span>""" else ""}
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
                                <td align="center" bgcolor="$primaryHex" style="background-color:$primaryHex; padding:0; line-height:0; font-size:0;">
                                    <div style="width:0; height:0; margin:0 auto; border-left:14px solid transparent; border-right:14px solid transparent; border-top:12px solid $secondaryHex;"></div>
                                </td>
                            </tr>

                            <!-- SECTION 2: BRIGHT CYAN DISPATCH SUMMARY -->
                            <tr>
                                <td align="center" bgcolor="$primaryHex" style="background-color:$primaryHex; background:linear-gradient(135deg, $primaryHex 0%, #00A3E0 55%, #0EA5E9 100%); padding:14px 20px 22px 20px; text-align:center; color:#FFFFFF;">
                                    <div style="margin-bottom:4px; font-size:13px; font-weight:800; letter-spacing:0.8px; color:#FFFFFF;">
                                        DATE OF <span style="background-color:$accentHex; color:#081B4E; padding:2px 8px; font-size:12px; font-weight:900; border-radius:999px; display:inline-block;">SERVICE</span>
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
                                        <div style="display:inline-block; background-color:$primaryHex; background:linear-gradient(135deg, $primaryHex 0%, #00A3E0 50%, #38BDF8 100%); border-radius:10px; padding:9px 18px; text-align:center; border:1px solid #7DD3FC;">
                                            <div style="font-weight:900; font-size:13px; color:#081B4E; letter-spacing:0.6px;">${if (isFoundingBrand) "RAINBOW POOLS" else safeCompanyUpper}</div>
                                            ${if (isFoundingBrand) """<div style="font-weight:800; font-size:9px; color:#081B4E; letter-spacing:1.2px;">UNLIMITED LLC</div>""" else """<div style="font-weight:800; font-size:9px; color:#081B4E; letter-spacing:1.2px;">VERIFIED POOL SERVICE</div>"""}
                                            <div style="font-weight:900; font-size:12px; color:#FFFFFF; margin-top:2px;">$safePhone</div>
                                        </div>
                                    </div>

                                    <div style="font-size:14px; font-weight:bold; color:#FFFFFF; margin-bottom:3px;">
                                        $safeCompanyName
                                    </div>
                                    ${run {
                                        val resolvedAddress = branding.officeAddress.trim().ifBlank {
                                            if (isFoundingBrand) "5350 Bogdonoff Drive\nSeffner FL 33584" else ""
                                        }
                                        val addrHtml = if (resolvedAddress.isNotBlank()) {
                                            """<div style="font-size:12.5px; color:#94A3B8; line-height:1.4; margin-bottom:6px;">${escapeHtml(resolvedAddress).replace("\n", "<br>")}</div>"""
                                        } else ""
                                        val licHtml = branding.licenseNumber.trim().takeIf { it.isNotEmpty() }?.let {
                                            """<div style="font-size:11px; color:#7DD3FC; font-weight:700; letter-spacing:0.5px; margin-bottom:6px;">LICENSE #${escapeHtml(it)}</div>"""
                                        }.orEmpty()
                                        addrHtml + licHtml
                                    }}

                                    <div style="font-size:13px; margin-bottom:4px;">
                                        <a href="tel:$safePhoneHref" style="color:#38BDF8; text-decoration:none; font-weight:600;">$safePhone</a>
                                        &nbsp;&#8226;&nbsp;
                                        <a href="mailto:$safeSenderEmail" style="color:#38BDF8; text-decoration:none; font-weight:600;">$safeSenderEmail</a>
                                    </div>
                                    ${run {
                                        val rawWeb = branding.websiteUrl.trim().ifBlank {
                                            if (isFoundingBrand) "https://rainbowpoolsunlimited.business.site" else ""
                                        }
                                        if (rawWeb.isNotBlank()) {
                                            val hrefWeb = sanitizeHttpUrl(
                                                if (rawWeb.startsWith("http://", true) || rawWeb.startsWith("https://", true)) rawWeb else "https://$rawWeb",
                                                "https://rainbowpoolsunlimited.business.site"
                                            )
                                            val displayWeb = escapeHtml(rawWeb.removePrefix("https://").removePrefix("http://"))
                                            """<div style="font-size:12.5px; margin-bottom:14px;"><a href="${escapeHtml(hrefWeb)}" style="color:#7DD3FC; text-decoration:underline;">$displayWeb</a></div>"""
                                        } else ""
                                    }}
                                    ${if (isFoundingBrand) """

                                    <div style="margin-top:14px; border-top:1px solid #1E293B; padding-top:16px;">
                                        <div style="font-size:12.5px; color:#E2E8F0; margin-bottom:10px; font-weight:600;">
                                            ---Don&#39;t forget to give us a Review on Google!---
                                        </div>
                                        <div>
                                            <a href="https://g.page/r/Cfe3JIYIEGCsEB0/review" style="display:inline-block; background-color:$accentHex; background:linear-gradient(135deg, $accentHex 0%, #F59E0B 100%); color:#081B4E; text-decoration:none; font-weight:900; font-size:13px; padding:10px 20px; border-radius:999px; margin-bottom:8px;">&#9733; Leave a 5-Star Google Review</a>
                                        </div>
                                        <div style="font-size:11px; margin-top:4px;">
                                            <a href="https://g.page/r/Cfe3JIYIEGCsEB0/review" style="color:#38BDF8; text-decoration:underline; word-break:break-all;">https://g.page/r/Cfe3JIYIEGCsEB0/review</a>
                                        </div>
                                    </div>
                                    """ else ""}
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
        companyPhone: String = "(813) 701-4485",
        branding: CompanyBranding = CompanyBranding(),
        fundingConfig: DirectFundingConfig? = null,
        context: Context? = null
    ): String {
        val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.US)
        val formattedDate = dateFormat.format(Date(invoice.issueDate))
        val safeName = escapeHtml(invoice.customerName.ifBlank { "Valued Customer" })
        val resolvedBrandName = branding.companyName.ifBlank { companyName }.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val effectiveCompany = if (companyName != EmailConfig.DEFAULT_SENDER_NAME && branding.companyName == TenantConstants.FOUNDING_COMPANY_NAME) {
            companyName
        } else {
            resolvedBrandName
        }
        val isFoundingBrand = effectiveCompany.equals(TenantConstants.FOUNDING_COMPANY_NAME, ignoreCase = true) ||
            effectiveCompany.startsWith("Rainbow Pools", ignoreCase = true)
        val safeCompany = escapeHtml(effectiveCompany.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val resolvedEmail = branding.supportEmail.ifBlank { senderEmail }.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL }
        val resolvedPhone = branding.supportPhone.ifBlank { companyPhone }.ifBlank { "(813) 701-4485" }
        val safeSenderEmail = escapeHtml(resolvedEmail)
        val safePhone = escapeHtml(resolvedPhone)
        val safeDesc = escapeHtml(invoice.description.ifBlank { "Regular Pool Maintenance & Chemical Service" })
        val formattedAmount = String.format(Locale.US, "$%,.2f", invoice.amount)
        val isPaid = invoice.status.equals("PAID", ignoreCase = true)
        val statusBadgeColor = if (isPaid) "#6EE7B7" else "#FDE68A"
        val statusBgColor = if (isPaid) "#0C3B3A" else "#3E2E14"
        val zelleRecipient = escapeHtml(
            fundingConfig?.zelleHandle?.trim()?.takeIf { it.isNotEmpty() }
                ?: "$resolvedPhone or $resolvedEmail"
        )
        val cashAppTag = fundingConfig?.normalizedCashAppTag.orEmpty()
        val safeCashAppTag = escapeHtml(cashAppTag)
        val cashAppUrl = fundingConfig?.cashAppPayUrl?.takeIf { it.isNotEmpty() }?.let { escapeHtml(sanitizeHttpUrl(it, "https://cash.app/")) }
        val primaryHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.primaryColorHex, "#0284C7") else "#0284C7"
        val secondaryHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.secondaryColorHex, "#0B2257") else "#0B2257"
        val accentHex = if (branding.isCustomThemeEnabled) sanitizeHexColor(branding.accentColorHex, "#F5BD02") else "#F5BD02"
        val brandLogoHtml = buildBrandHeaderHtml(
            context = context,
            branding = branding,
            effectiveCompanyName = effectiveCompany,
            primaryHex = primaryHex,
            accentHex = accentHex
        )

        val unpaidFundingHtml = buildString {
            append("""<div style="font-size:11px; font-weight:800; letter-spacing:1.1px; text-transform:uppercase; color:#E0F2FE; margin-bottom:10px;">PREFERRED PAYMENT: ZELLE &amp; CASH APP</div>""")
            append("""<div style="text-align:left; background-color:#0B2257; border:1px solid #38BDF8; border-radius:12px; padding:12px 14px; font-size:13px; color:#FFFFFF; line-height:1.6;">""")
            append("""<div><strong style="color:#C084FC;">Zelle:</strong> $zelleRecipient</div>""")
            if (safeCashAppTag.isNotEmpty()) {
                append("""<div style="margin-top:4px;"><strong style="color:#4ADE80;">Cash App:</strong> $safeCashAppTag</div>""")
            } else {
                append("""<div style="margin-top:4px;"><strong style="color:#4ADE80;">Cash App:</strong> Accepted &mdash; reply or text $safePhone for our ${'$'}Cashtag</div>""")
            }
            append("""<div style="margin-top:6px; font-size:11.5px; color:#BAE6FD;">Include <strong>${escapeHtml(invoice.invoiceNumber)}</strong> in your payment memo.</div>""")
            append("""</div>""")
            if (!cashAppUrl.isNullOrBlank()) {
                append("""<div style="margin-top:12px;"><a href="$cashAppUrl" style="display:inline-block; background-color:#00D632; color:#052E16; text-decoration:none; font-weight:900; font-size:13.5px; padding:11px 22px; border-radius:999px;">Pay with Cash App ($safeCashAppTag) &rarr;</a></div>""")
            }
            append("""<div style="font-size:11.5px; color:#E0F2FE; margin-top:8px;">Fast Zero-Fee Direct Funding &bull; Zelle &amp; Cash App Preferred</div>""")
        }

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>Invoice ${escapeHtml(invoice.invoiceNumber)} - $safeCompany</title>
            <style>
                * { -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                @page { margin: 0.35in; }
                @media print { body { padding: 0 !important; background-color: #091124 !important; } }
            </style>
        </head>
        <body style="margin:0; padding:12px; background-color:#091124; font-family:-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color:#FFFFFF;">
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#091124">
                <tr>
                    <td align="center" style="padding:8px 4px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#131B2E" style="max-width:480px; width:100%; margin:0 auto; background-color:#131B2E; border-radius:16px; overflow:hidden; border:1px solid #233356;">
                            <tr>
                                <td align="center" bgcolor="$secondaryHex" style="background-color:$secondaryHex; background:linear-gradient(155deg, #061539 0%, $secondaryHex 58%, $primaryHex 100%); padding:24px 20px; text-align:center;">
                                    $brandLogoHtml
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
                                <td align="center" bgcolor="$primaryHex" style="background-color:$primaryHex; background:linear-gradient(180deg, $primaryHex 0%, #0840A5 100%); padding:20px; text-align:center;">
                                    ${if (!isPaid) unpaidFundingHtml else """
                                    <div style="font-size:14px; font-weight:800; color:#6EE7B7;">&#10003; Thank you! This invoice is paid in full (${escapeHtml(invoice.paymentMethod.ifBlank { "Paid" })}).</div>
                                    """}
                                </td>
                            </tr>
                            <tr>
                                <td align="center" bgcolor="#111827" style="background-color:#111827; padding:20px; text-align:center; color:#CBD5E1;">
                                    <div style="font-size:14px; font-weight:bold; color:#FFFFFF;">$safeCompany</div>
                                    ${run {
                                        val resolvedAddress = branding.officeAddress.trim().ifBlank {
                                            if (isFoundingBrand) "5350 Bogdonoff Drive • Seffner FL 33584" else ""
                                        }
                                        val addrHtml = if (resolvedAddress.isNotBlank()) {
                                            """<div style="font-size:12.5px; color:#94A3B8; margin:4px 0 6px 0;">${escapeHtml(resolvedAddress).replace("\n", " • ")}</div>"""
                                        } else ""
                                        val licHtml = branding.licenseNumber.trim().takeIf { it.isNotEmpty() }?.let {
                                            """<div style="font-size:11px; color:#7DD3FC; font-weight:700; letter-spacing:0.5px; margin-bottom:6px;">LICENSE #${escapeHtml(it)}</div>"""
                                        }.orEmpty()
                                        addrHtml + licHtml
                                    }}
                                    <div style="font-size:12.5px;">
                                        <a href="tel:${safePhone.filter { it.isDigit() }}" style="color:#38BDF8; text-decoration:none;">$safePhone</a>
                                        &nbsp;&#8226;&nbsp;
                                        <a href="mailto:$safeSenderEmail" style="color:#38BDF8; text-decoration:none;">$safeSenderEmail</a>
                                    </div>
                                    ${branding.websiteUrl.trim().takeIf { it.isNotEmpty() }?.let { rawWeb ->
                                        val hrefWeb = sanitizeHttpUrl(
                                            if (rawWeb.startsWith("http://", true) || rawWeb.startsWith("https://", true)) rawWeb else "https://$rawWeb",
                                            "https://rainbowpoolsunlimited.business.site"
                                        )
                                        val displayWeb = escapeHtml(rawWeb.removePrefix("https://").removePrefix("http://"))
                                        """<div style="font-size:12px; margin-top:4px;"><a href="${escapeHtml(hrefWeb)}" style="color:#7DD3FC; text-decoration:underline;">$displayWeb</a></div>"""
                                    }.orEmpty()}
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
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485",
        fundingConfig: DirectFundingConfig? = null
    ): String = buildString {
        appendLine("Hello ${invoice.customerName},")
        appendLine()
        appendLine("Invoice: ${invoice.invoiceNumber}")
        appendLine("Service: ${invoice.description}")
        appendLine("Amount: $${"%.2f".format(Locale.US, invoice.amount)} (${invoice.status})")
        if (!invoice.status.equals("PAID", ignoreCase = true)) {
            val zelle = fundingConfig?.zelleHandle?.trim()?.takeIf { it.isNotEmpty() }
                ?: "$companyPhone or $senderEmail"
            val cashTag = fundingConfig?.normalizedCashAppTag.orEmpty()
            appendLine()
            appendLine("Preferred Payment (Zelle & Cash App):")
            appendLine("• Zelle: $zelle")
            if (cashTag.isNotEmpty()) {
                appendLine("• Cash App: $cashTag (${fundingConfig?.cashAppPayUrl.orEmpty()})")
            } else {
                appendLine("• Cash App: Accepted — reply or text $companyPhone for our \$Cashtag")
            }
            appendLine("Please include ${invoice.invoiceNumber} in the payment memo.")
        }
        appendLine()
        appendLine("$companyName | $senderEmail")
    }

    /**
     * Strictly restricts dynamic links to http:// or https:// to block javascript:, data:, or file: URI injection.
     */
    fun sanitizeHttpUrl(rawUrl: String?, fallback: String = "https://checkout.stripe.com/"): String {
        val candidate = rawUrl?.replace("\r", "")?.replace("\n", "")?.trim().orEmpty()
        if (candidate.isEmpty()) return fallback
        val lower = candidate.lowercase(Locale.US)
        return if (lower.startsWith("https://") || lower.startsWith("http://")) {
            candidate
        } else {
            fallback
        }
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
        companyPhone: String = "(813) 701-4485",
        branding: CompanyBranding = CompanyBranding()
    ) {
        try {
            val effectiveBrandName = branding.companyName.ifBlank { companyName }.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
            val shareText = formatReportText(report, effectiveBrandName, parameters, senderEmail, companyPhone)
            val shareHtml = formatHtmlReport(report, context, effectiveBrandName, parameters, senderEmail, companyPhone, branding = branding)
            val subject = "Your Pool Is Now Sparkling Clean! - $effectiveBrandName Service Report"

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

    /**
     * Scales a captured Bitmap to <= maxDim px and encodes as a compact JPEG Data URL
     * so repair photos sync across Android, Cloud Firestore, and Desktop Web Admin Portal cleanly.
     */
    fun bitmapToCompactDataUrl(bitmap: Bitmap, maxDim: Int = 720): String {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val scale = if (w > maxDim || h > maxDim) {
            maxDim.toFloat() / maxOf(w, h).toFloat()
        } else 1f
        val targetBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        targetBitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    fun uriToCompactDataUrl(context: Context, sourceUri: Uri, maxDim: Int = 720): String? {
        return try {
            val bmp = decodeDownsampledBitmap(context, sourceUri.toString(), maxDim) ?: return null
            try {
                bitmapToCompactDataUrl(bmp, maxDim)
            } finally {
                bmp.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodePhotoModelForCompose(photo: String): Any? {
        if (photo.isBlank()) return null
        if (photo.startsWith("data:image")) {
            val safeDataUri = sanitizeRasterDataImageUri(photo) ?: return null
            val commaIdx = safeDataUri.indexOf(',')
            if (commaIdx > 0) {
                return runCatching {
                    Base64.decode(safeDataUri.substring(commaIdx + 1), Base64.DEFAULT)
                }.getOrNull()
            }
        }
        return runCatching { Uri.parse(photo) }.getOrNull()
    }

    private fun escapeHtmlBasic(value: String): String = escapeHtml(value)

    fun buildRepairReportInlineAttachments(
        workOrder: com.example.data.model.WorkOrder
    ): List<InlineImageAttachment> {
        val rep = workOrder.effectiveReport()
        val attachments = mutableListOf<InlineImageAttachment>()
        rep.photos.forEachIndexed { idx, raw ->
            val safeDataUri = sanitizeRasterDataImageUri(raw) ?: return@forEachIndexed
            val commaIdx = safeDataUri.indexOf(',')
            if (commaIdx <= 0 || commaIdx >= safeDataUri.length - 1) return@forEachIndexed
            val header = safeDataUri.substring(0, commaIdx).lowercase(Locale.US)
            val rawMime = header.removePrefix("data:").substringBefore(';')
            val (mimeType, ext) = when (rawMime) {
                "image/png" -> "image/png" to "png"
                "image/webp" -> "image/webp" to "webp"
                "image/gif" -> "image/gif" to "gif"
                "image/jpeg", "image/jpg" -> "image/jpeg" to "jpg"
                else -> return@forEachIndexed
            }
            val b64Payload = safeDataUri.substring(commaIdx + 1).trim()
            val bytes = runCatching { Base64.decode(b64Payload, Base64.DEFAULT) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                attachments.add(
                    InlineImageAttachment(
                        contentId = "repair_photo_${idx + 1}",
                        bytes = bytes,
                        mimeType = mimeType,
                        fileName = "repair-photo-${idx + 1}.$ext"
                    )
                )
            }
        }
        return attachments
    }

    fun formatRepairReportPlainText(
        workOrder: com.example.data.model.WorkOrder,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        companyPhone: String = "(813) 701-4485"
    ): String {
        val rep = workOrder.effectiveReport()
        val resolvedCompany = companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val resolvedPhone = companyPhone.ifBlank { "(813) 701-4485" }
        val ts = rep.completedAt ?: workOrder.lastModified
        return buildString {
            appendLine("$resolvedCompany — Repair & Work Order Report")
            appendLine("Customer: ${workOrder.customerName}")
            appendLine("Category: ${workOrder.category}")
            appendLine("Status: ${workOrder.status}")
            appendLine("Completed By: ${rep.technicianName}")
            appendLine("Date & Time: ${formatReportDate(ts)}")
            appendLine()
            appendLine("Work Performed:")
            appendLine(rep.workPerformed.ifBlank { "Repair & equipment service completed." })
            if (rep.partsReplaced.isNotBlank()) {
                appendLine()
                appendLine("Parts & Materials Replaced:")
                appendLine(rep.partsReplaced)
            }
            appendLine()
            appendLine(
                if (rep.equipmentTested) "Equipment tested, leak-checked & verified safe on departure."
                else "Equipment inspection documented."
            )
            appendLine("Completion Photos Attached: ${rep.photos.size}")
            appendLine()
            appendLine("Questions? Call $resolvedPhone.")
        }
    }

    fun formatRepairReportHtml(
        workOrder: com.example.data.model.WorkOrder,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485",
        useCidPhotos: Boolean = false
    ): String {
        val rep = workOrder.effectiveReport()
        val ts = rep.completedAt ?: workOrder.lastModified
        val dateStr = formatReportDate(ts)
        val rawCompany = companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val resolvedCompany = escapeHtmlBasic(rawCompany)
        val resolvedPhone = escapeHtmlBasic(companyPhone.ifBlank { "(813) 701-4485" })
        val resolvedEmail = escapeHtmlBasic(senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL })
        val companyWords = rawCompany.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val initials = escapeHtmlBasic(
            if (companyWords.size >= 2) "${companyWords[0].first()}${companyWords[1].first()}".uppercase(Locale.US)
            else rawCompany.take(2).uppercase(Locale.US).ifBlank { "RP" }
        )
        val rawStatus = workOrder.status.trim().uppercase(Locale.US).replace(Regex("\\s+"), "_")
        val statusLabel = when (rawStatus) {
            "OPEN" -> "Open"
            "SCHEDULED" -> "Scheduled"
            "IN_PROGRESS" -> "In Progress"
            "COMPLETED" -> "Completed"
            "BILLED" -> "Billed"
            "ARCHIVED" -> "Archived"
            else -> rawStatus.replace('_', ' ').lowercase(Locale.US)
                .replaceFirstChar { it.titlecase(Locale.US) }
        }
        val (statusBg, statusColor) = when (rawStatus) {
            "COMPLETED", "BILLED" -> "#d1fae5" to "#047857"
            "IN_PROGRESS" -> "#e0f2fe" to "#0369a1"
            else -> "#fef3c7" to "#b45309"
        }
        val cleanRef = (rep.id.ifBlank { workOrder.id })
            .filter { it.isLetterOrDigit() }
            .takeLast(6)
            .uppercase(Locale.US)
            .ifBlank { "REPORT" }
        val photosHtml = rep.photos.mapIndexedNotNull { idx, raw ->
            val safeDataUri = sanitizeRasterDataImageUri(raw) ?: return@mapIndexedNotNull null
            val src = if (useCidPhotos) "cid:repair_photo_${idx + 1}" else escapeHtml(safeDataUri)
            """<div style="margin:0 0 12px 0;">
                <img src="$src" alt="Repair Photo ${idx + 1}" style="display:block;width:100%;max-width:100%;height:auto;max-height:260px;object-fit:cover;border-radius:10px;border:1px solid #cbd5e1;"/>
                <div style="font-size:11px;color:#475569;margin-top:4px;text-align:center;">Photo Proof #${idx + 1}</div>
            </div>"""
        }.joinToString("")

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8"/>
          <meta name="viewport" content="width=device-width,initial-scale=1.0"/>
          <title>$resolvedCompany — Repair Report</title>
        </head>
        <body style="margin:0;padding:10px 6px;background-color:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0f172a;-webkit-text-size-adjust:100%;">
          <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:560px;margin:0 auto;background-color:#ffffff;border-radius:14px;border:1px solid #cbd5e1;border-collapse:separate;overflow:hidden;">
            <tr>
              <td style="background-color:#07193b;background:linear-gradient(135deg,#07193b 0%,#0369a1 100%);padding:18px 16px;color:#ffffff;border-bottom:4px solid #f5bd02;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;margin-bottom:10px;">
                  <tr>
                    <td width="52" style="width:52px;vertical-align:middle;padding-right:10px;">
                      <div style="display:inline-block;width:42px;height:42px;line-height:38px;text-align:center;border-radius:11px;background-color:#0284c7;border:2px solid #f5bd02;color:#ffffff;font-weight:900;font-size:15px;letter-spacing:0.8px;box-sizing:border-box;">$initials</div>
                    </td>
                    <td style="vertical-align:middle;">
                      <div style="font-size:15px;font-weight:900;color:#ffffff;line-height:1.25;">$resolvedCompany</div>
                      <div style="font-size:10.5px;font-weight:800;letter-spacing:0.9px;color:#bae6fd;text-transform:uppercase;margin-top:2px;">Repair &amp; Work Order Report</div>
                    </td>
                  </tr>
                </table>
                <div style="font-size:20px;font-weight:900;color:#ffffff;line-height:1.25;margin:0 0 8px 0;word-break:break-word;">${escapeHtmlBasic(workOrder.category)}</div>
                <div style="font-size:12.5px;color:#e0f2fe;line-height:1.45;word-break:break-word;">Prepared for <strong style="color:#ffffff;">${escapeHtmlBasic(workOrder.customerName)}</strong> &bull; Ref <strong style="color:#ffffff;">#${escapeHtmlBasic(cleanRef)}</strong></div>
              </td>
            </tr>
            <tr>
              <td style="padding:16px;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;table-layout:fixed;border-collapse:collapse;background-color:#f8fafc;border-radius:10px;border:1px solid #e2e8f0;margin-bottom:16px;">
                  <tr>
                    <td width="50%" style="width:50%;padding:11px 12px;vertical-align:top;border-right:1px solid #e2e8f0;border-bottom:1px solid #e2e8f0;word-wrap:break-word;">
                      <div style="font-size:10px;line-height:1.3;letter-spacing:0.6px;color:#64748b;font-weight:800;text-transform:uppercase;margin-bottom:4px;">Technician</div>
                      <div style="font-size:13.5px;line-height:1.35;font-weight:700;color:#0f172a;word-break:break-word;">${escapeHtmlBasic(rep.technicianName)}</div>
                    </td>
                    <td width="50%" style="width:50%;padding:11px 12px;vertical-align:top;border-bottom:1px solid #e2e8f0;word-wrap:break-word;">
                      <div style="font-size:10px;line-height:1.3;letter-spacing:0.6px;color:#64748b;font-weight:800;text-transform:uppercase;margin-bottom:5px;">Status</div>
                      <span style="display:inline-block;padding:3px 9px;border-radius:999px;background-color:$statusBg;color:$statusColor;font-size:12px;font-weight:800;line-height:1.25;">${escapeHtmlBasic(statusLabel)}</span>
                    </td>
                  </tr>
                  <tr>
                    <td width="50%" style="width:50%;padding:11px 12px;vertical-align:top;border-right:1px solid #e2e8f0;word-wrap:break-word;">
                      <div style="font-size:10px;line-height:1.3;letter-spacing:0.6px;color:#64748b;font-weight:800;text-transform:uppercase;margin-bottom:4px;">Date &amp; Time</div>
                      <div style="font-size:13px;line-height:1.35;font-weight:700;color:#0f172a;word-break:break-word;">${escapeHtmlBasic(dateStr)}</div>
                    </td>
                    <td width="50%" style="width:50%;padding:11px 12px;vertical-align:top;word-wrap:break-word;">
                      <div style="font-size:10px;line-height:1.3;letter-spacing:0.6px;color:#64748b;font-weight:800;text-transform:uppercase;margin-bottom:4px;">Photos</div>
                      <div style="font-size:13.5px;line-height:1.35;font-weight:800;color:#0369a1;">${rep.photos.size} attached</div>
                    </td>
                  </tr>
                </table>
                <div style="margin-bottom:14px;">
                  <div style="font-size:11.5px;font-weight:800;letter-spacing:0.5px;color:#0369a1;text-transform:uppercase;margin-bottom:5px;">Work Performed &amp; Diagnosis</div>
                  <div style="font-size:13.5px;line-height:1.5;color:#0f172a;background-color:#f0f9ff;padding:12px;border-radius:10px;border-left:4px solid #0284c7;word-break:break-word;">${escapeHtmlBasic(rep.workPerformed.ifBlank { "Repair & equipment service completed." })}</div>
                </div>
                ${if (rep.partsReplaced.isNotBlank()) """
                <div style="margin-bottom:14px;">
                  <div style="font-size:11.5px;font-weight:800;letter-spacing:0.5px;color:#0369a1;text-transform:uppercase;margin-bottom:5px;">Parts &amp; Materials Used</div>
                  <div style="font-size:13.5px;line-height:1.5;color:#0f172a;background-color:#f8fafc;padding:10px 12px;border-radius:10px;border:1px solid #e2e8f0;word-break:break-word;">${escapeHtmlBasic(rep.partsReplaced)}</div>
                </div>""" else ""}
                <div style="margin-bottom:14px;padding:10px 12px;border-radius:10px;background-color:${if (rep.equipmentTested) "#ecfdf5" else "#f8fafc"};border:1px solid ${if (rep.equipmentTested) "#a7f3d0" else "#e2e8f0"};font-size:12.5px;font-weight:700;color:${if (rep.equipmentTested) "#047857" else "#475569"};line-height:1.4;">
                  ${if (rep.equipmentTested) "&#10003; Equipment tested, leak-checked &amp; verified safe on departure" else "&#9745; Equipment inspection documented"}
                </div>
                ${if (photosHtml.isNotBlank()) """
                <div style="margin-top:14px;">
                  <div style="font-size:11.5px;font-weight:800;letter-spacing:0.5px;color:#0369a1;text-transform:uppercase;margin-bottom:8px;">Repair Photo Proof (${rep.photos.size})</div>
                  $photosHtml
                </div>""" else ""}
                <hr style="border:none;border-top:1px solid #e2e8f0;margin:18px 0 14px 0;"/>
                <div style="font-size:12px;color:#64748b;line-height:1.45;">Questions about this repair? Reply to <a href="mailto:$resolvedEmail" style="color:#0284c7;text-decoration:underline;">$resolvedEmail</a> or call $resolvedPhone.</div>
              </td>
            </tr>
          </table>
        </body>
        </html>
        """.trimIndent()
    }
}
