package com.example.util

import com.example.data.model.ChemicalEntity
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Inflater
import kotlin.math.abs

data class ParsedInvoiceLineItem(
    val sku: String,
    val description: String,
    val invoiceUnit: String,
    val quantityPurchased: Double,
    val rawInvoiceUnitPrice: Double,
    val extensionTotal: Double,
    val totalWeightLbs: Double? = null,
    val serviceChemicalType: ServiceChemicalType? = null,
    val inventoryUnit: String,
    val inventoryUnitsPerInvoiceUnit: Double,
    val normalizedUnitCostPreTax: Double,
    val defaultInventoryName: String,
    val defaultCategory: String,
    val defaultReorderThreshold: Double
) {
    fun effectiveUnitCost(includeTax: Boolean, taxRate: Double): Double {
        val multiplier = if (includeTax && taxRate > 0.0) 1.0 + taxRate else 1.0
        return ChemicalInventoryDeductionEngine.round2(normalizedUnitCostPreTax * multiplier)
    }

    fun purchasedInventoryQuantity(): Double =
        ChemicalInventoryDeductionEngine.round2(quantityPurchased * inventoryUnitsPerInvoiceUnit)
}

data class ParsedSupplierInvoice(
    val invoiceNumber: String,
    val invoiceDate: String,
    val vendorName: String,
    val merchandiseTotal: Double,
    val salesTax: Double,
    val taxRate: Double,
    val lineItems: List<ParsedInvoiceLineItem>,
    val sourceLabel: String = ""
)

data class InvoicePriceApplicationResult(
    val updatedChemicals: List<ChemicalEntity>,
    val newlyCreatedChemicals: List<ChemicalEntity>,
    val matchedLineCount: Int
) {
    val allAffected: List<ChemicalEntity>
        get() = updatedChemicals + newlyCreatedChemicals
}

/**
 * Extracts text directly from supplier invoice PDFs (such as SCP Distributors / PoolCorp)
 * using standard FlateDecode decompression, parses SKU lines and container sizes
 * (e.g. 2.5-gal Chlorine Jugs, 4-gal Muriatic Acid Cases, 40# Salt Bags, 2oz Bottles),
 * and calculates exact per-inventory-unit chemical costs.
 */
object SupplierInvoicePriceParser {

    const val DEFAULT_FL_TAX_RATE = 0.075

    // Old placeholder unit costs prior to SCP invoice calibration
    private val LEGACY_PLACEHOLDER_COSTS = mapOf(
        ServiceChemicalType.LIQUID_CHLORINE to setOf(0.0, 4.50),
        ServiceChemicalType.MURIATIC_ACID to setOf(0.0, 7.50),
        ServiceChemicalType.SALT to setOf(0.0, 8.50, 0.22)
    )

    /**
     * Verified baseline invoices uploaded from SCP Distributors LLC (Rainbow Pools Unlimited LLC, Cust #303245):
     *  - #56020161 (09/14/26): 6x AAA-50-1010 Chlorine 2.5-gal Jug @ $4.93 ($1.97/gal),
     *                          1x AAA-50-8602 Muriatic Acid 4/CS Gal @ $18.11 ($4.53/gal),
     *                          1x JCK-50-806 Surface Magic Cleaner 2oz Btl @ $6.77 ($6.77/btl)
     *  - #T9001354 (09/29/26): 7x AAA-50-1010 Chlorine 2.5-gal Jug @ $4.93 ($1.97/gal),
     *                          1x AAA-50-8602 Muriatic Acid 4/CS Gal @ $18.11 ($4.53/gal),
     *                          2x AAA-50-3460 40# Pool Salt Bag @ $6.60 ($6.60/bag)
     *  - #T9004281 (10/29/26): 12x AAA-50-1010 Chlorine 2.5-gal Jug @ $4.93 ($1.97/gal),
     *                          1x AAA-50-8602 Muriatic Acid 4/CS Gal @ $18.11 ($4.53/gal)
     */
    val BUNDLED_SCP_INVOICES: List<ParsedSupplierInvoice> = listOf(
        ParsedSupplierInvoice(
            invoiceNumber = "56020161",
            invoiceDate = "09/14/26",
            vendorName = "SCP Distributors LLC (Tampa)",
            merchandiseTotal = 54.46,
            salesTax = 4.08,
            taxRate = 0.075,
            sourceLabel = "Uploaded Invoice #56020161",
            lineItems = listOf(
                ParsedInvoiceLineItem(
                    sku = "AAA-50-1010",
                    description = "Bulk Chlorine Sod Hypo (2.5-gal Jug)",
                    invoiceUnit = "JUG",
                    quantityPurchased = 6.0,
                    rawInvoiceUnitPrice = 4.93,
                    extensionTotal = 29.58,
                    totalWeightLbs = 146.25,
                    serviceChemicalType = ServiceChemicalType.LIQUID_CHLORINE,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 2.5,
                    normalizedUnitCostPreTax = 1.97,
                    defaultInventoryName = "Liquid Chlorine (12.5%)",
                    defaultCategory = "Sanitizer",
                    defaultReorderThreshold = 4.0
                ),
                ParsedInvoiceLineItem(
                    sku = "AAA-50-8602",
                    description = "No Deposit Muriatic Acid (4/CS Gal)",
                    invoiceUnit = "CS",
                    quantityPurchased = 1.0,
                    rawInvoiceUnitPrice = 18.11,
                    extensionTotal = 18.11,
                    totalWeightLbs = 40.0,
                    serviceChemicalType = ServiceChemicalType.MURIATIC_ACID,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 4.0,
                    normalizedUnitCostPreTax = 4.53,
                    defaultInventoryName = "31.45% Muriatic Acid",
                    defaultCategory = "pH Balancer",
                    defaultReorderThreshold = 2.0
                ),
                ParsedInvoiceLineItem(
                    sku = "JCK-50-806",
                    description = "Jack's Magic Surface Magic Cleaner (2oz)",
                    invoiceUnit = "BTL",
                    quantityPurchased = 1.0,
                    rawInvoiceUnitPrice = 6.77,
                    extensionTotal = 6.77,
                    totalWeightLbs = 0.15,
                    serviceChemicalType = null,
                    inventoryUnit = "Bottle (2oz)",
                    inventoryUnitsPerInvoiceUnit = 1.0,
                    normalizedUnitCostPreTax = 6.77,
                    defaultInventoryName = "Surface Magic Cleaner (2oz)",
                    defaultCategory = "Specialty",
                    defaultReorderThreshold = 2.0
                )
            )
        ),
        ParsedSupplierInvoice(
            invoiceNumber = "T9001354",
            invoiceDate = "09/29/26",
            vendorName = "SCP / NPT Dist. (Tampa)",
            merchandiseTotal = 65.82,
            salesTax = 4.94,
            taxRate = 0.075,
            sourceLabel = "Uploaded Invoice #T9001354",
            lineItems = listOf(
                ParsedInvoiceLineItem(
                    sku = "AAA-50-1010",
                    description = "Bulk Chlorine Sod Hypo (2.5-gal Jug)",
                    invoiceUnit = "JUG",
                    quantityPurchased = 7.0,
                    rawInvoiceUnitPrice = 4.93,
                    extensionTotal = 34.51,
                    totalWeightLbs = 170.63,
                    serviceChemicalType = ServiceChemicalType.LIQUID_CHLORINE,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 2.5,
                    normalizedUnitCostPreTax = 1.97,
                    defaultInventoryName = "Liquid Chlorine (12.5%)",
                    defaultCategory = "Sanitizer",
                    defaultReorderThreshold = 4.0
                ),
                ParsedInvoiceLineItem(
                    sku = "AAA-50-8602",
                    description = "No Deposit Muriatic Acid (4/CS Gal)",
                    invoiceUnit = "CS",
                    quantityPurchased = 1.0,
                    rawInvoiceUnitPrice = 18.11,
                    extensionTotal = 18.11,
                    totalWeightLbs = 40.0,
                    serviceChemicalType = ServiceChemicalType.MURIATIC_ACID,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 4.0,
                    normalizedUnitCostPreTax = 4.53,
                    defaultInventoryName = "31.45% Muriatic Acid",
                    defaultCategory = "pH Balancer",
                    defaultReorderThreshold = 2.0
                ),
                ParsedInvoiceLineItem(
                    sku = "AAA-50-3460",
                    description = "40# Pool Salt (SPS-40)",
                    invoiceUnit = "BAG",
                    quantityPurchased = 2.0,
                    rawInvoiceUnitPrice = 6.60,
                    extensionTotal = 13.20,
                    totalWeightLbs = 80.0,
                    serviceChemicalType = ServiceChemicalType.SALT,
                    inventoryUnit = "Bags (40lb)",
                    inventoryUnitsPerInvoiceUnit = 1.0,
                    normalizedUnitCostPreTax = 6.60,
                    defaultInventoryName = "Pure Pool Solar Salt",
                    defaultCategory = "Salt",
                    defaultReorderThreshold = 2.0
                )
            )
        ),
        ParsedSupplierInvoice(
            invoiceNumber = "T9004281",
            invoiceDate = "10/29/26",
            vendorName = "SCP / NPT Dist. (Tampa)",
            merchandiseTotal = 77.27,
            salesTax = 5.80,
            taxRate = 0.075,
            sourceLabel = "Uploaded Invoice #T9004281",
            lineItems = listOf(
                ParsedInvoiceLineItem(
                    sku = "AAA-50-1010",
                    description = "Bulk Chlorine Sod Hypo (2.5-gal Jug)",
                    invoiceUnit = "JUG",
                    quantityPurchased = 12.0,
                    rawInvoiceUnitPrice = 4.93,
                    extensionTotal = 59.16,
                    totalWeightLbs = 292.50,
                    serviceChemicalType = ServiceChemicalType.LIQUID_CHLORINE,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 2.5,
                    normalizedUnitCostPreTax = 1.97,
                    defaultInventoryName = "Liquid Chlorine (12.5%)",
                    defaultCategory = "Sanitizer",
                    defaultReorderThreshold = 4.0
                ),
                ParsedInvoiceLineItem(
                    sku = "AAA-50-8602",
                    description = "No Deposit Muriatic Acid (4/CS Gal)",
                    invoiceUnit = "CS",
                    quantityPurchased = 1.0,
                    rawInvoiceUnitPrice = 18.11,
                    extensionTotal = 18.11,
                    totalWeightLbs = 40.0,
                    serviceChemicalType = ServiceChemicalType.MURIATIC_ACID,
                    inventoryUnit = "Gallons",
                    inventoryUnitsPerInvoiceUnit = 4.0,
                    normalizedUnitCostPreTax = 4.53,
                    defaultInventoryName = "31.45% Muriatic Acid",
                    defaultCategory = "pH Balancer",
                    defaultReorderThreshold = 2.0
                )
            )
        )
    )

    /**
     * Consolidates the latest unit price per SKU / chemical type across a batch of invoices.
     */
    fun consolidateLatestLineItems(invoices: List<ParsedSupplierInvoice>): List<ParsedInvoiceLineItem> {
        val byKey = linkedMapOf<String, ParsedInvoiceLineItem>()
        for (inv in invoices) {
            for (item in inv.lineItems) {
                val key = item.serviceChemicalType?.name ?: item.sku.uppercase(Locale.US).ifBlank {
                    item.defaultInventoryName.lowercase(Locale.US)
                }
                byKey[key] = item
            }
        }
        return byKey.values.toList()
    }

    /**
     * Decompresses FlateDecode streams inside a standard PDF byte array and extracts PDF text tokens (`Tj` / `TJ`).
     */
    fun extractTokensFromPdfBytes(pdfBytes: ByteArray): List<String> {
        val rawLatin = String(pdfBytes, Charsets.ISO_8859_1)
        val tokens = mutableListOf<String>()
        val streamRegex = Regex("""stream\r?\n([\s\S]*?)\r?\nendstream""")
        val tjRegex = Regex("""\(((?:\\.|[^\\()])*)\)\s*Tj|\[((?:\\.|[^\]])*)\]\s*TJ""")
        val innerParenRegex = Regex("""\(((?:\\.|[^\\()])*)\)""")

        for (match in streamRegex.findAll(rawLatin)) {
            val streamData = match.groupValues[1].toByteArray(Charsets.ISO_8859_1)
            val decodedText = inflatePdfStream(streamData) ?: match.groupValues[1]
            for (op in tjRegex.findAll(decodedText)) {
                val single = op.groupValues[1]
                val array = op.groupValues[2]
                if (single.isNotEmpty()) {
                    val cleaned = unescapePdfLiteral(single).trim()
                    if (cleaned.isNotEmpty()) tokens.add(cleaned)
                } else if (array.isNotEmpty()) {
                    val joined = innerParenRegex.findAll(array)
                        .joinToString("") { unescapePdfLiteral(it.groupValues[1]) }
                        .trim()
                    if (joined.isNotEmpty()) tokens.add(joined)
                }
            }
        }
        return tokens
    }

    private fun inflatePdfStream(data: ByteArray): String? {
        if (data.size < 2) return null
        val inflater = Inflater()
        return try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream(data.size * 2)
            val buf = ByteArray(4096)
            var iterations = 0
            while (!inflater.finished() && iterations < 512) {
                iterations++
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buf, 0, count)
                }
            }
            if (out.size() > 0) String(out.toByteArray(), Charsets.ISO_8859_1) else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun unescapePdfLiteral(s: String): String =
        s.replace("\\(", "(")
            .replace("\\)", ")")
            .replace("\\\\", "\\")
            .replace("\\n", " ")
            .replace("\\r", " ")
            .replace("\\t", " ")

    fun parsePdfInvoice(pdfBytes: ByteArray, fileName: String = "Supplier Invoice.pdf"): ParsedSupplierInvoice? {
        val tokens = extractTokensFromPdfBytes(pdfBytes)
        if (tokens.isEmpty()) return null
        return parseInvoiceTokens(tokens, sourceLabel = fileName)
    }

    /**
     * Parses supplier invoices from plain text (e.g., pasted SCP invoice or email confirmation).
     */
    fun parsePlainTextInvoice(rawText: String, sourceLabel: String = "Pasted Invoice"): ParsedSupplierInvoice? {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return null
        // Split tokens while keeping SKU codes and descriptive phrases parseable
        val flat = lines.joinToString("\n")
        val invoiceNumber = Regex("""(?:Inv(?:oice)?\s*#?:?\s*)([A-Z0-9-]{4,20})""", RegexOption.IGNORE_CASE)
            .find(flat)?.groupValues?.getOrNull(1) ?: "INV-${System.currentTimeMillis() % 100000}"
        val invoiceDate = Regex("""\b(\d{2}/\d{2}/\d{2,4})\b""").find(flat)?.groupValues?.getOrNull(1) ?: ""
        val vendorName = when {
            flat.contains("SCP", ignoreCase = true) || flat.contains("POOLCORP", ignoreCase = true) -> "SCP Distributors LLC"
            flat.contains("HERITAGE", ignoreCase = true) -> "Heritage Pool Supply"
            flat.contains("LESLIE", ignoreCase = true) -> "Leslie's Pool Supplies"
            flat.contains("HORIZON", ignoreCase = true) -> "Horizon Pool Supply"
            else -> "Pool Chemical Supplier"
        }

        val (merchTotal, salesTax, taxRate) = extractInvoiceTotals(flat)
        val parsedItems = mutableListOf<ParsedInvoiceLineItem>()

        // 1) SCP / PoolCorp OCR line format:
        //    "1 AAA-50-1010 RQ AAA-1010 JUG 6 6 6 0 4.93 29.58"
        val scpOcrLineRegex = Regex(
            """(?:\d+\s+)?([A-Z]{2,4}-\d{2}-\d{3,5})\s+(?:[A-Z]{1,2}\s+)?(.+?)\s+(JUG|CS|CASE|BAG|BTL|GAL|EA|PAIL|BKT|DRUM|LB|LBS|QT)\s+(\d+(?:\.\d+)?)\s+\d+(?:\.\d+)?\s+(\d+(?:\.\d+)?)\s+\d+(?:\.\d+)?\s+(\d+\.\d{2})\s+(\d+\.\d{2})""",
            RegexOption.IGNORE_CASE
        )

        lines.forEachIndexed { idx, line ->
            val m = scpOcrLineRegex.find(line)
            if (m != null) {
                val sku = m.groupValues[1].uppercase(Locale.US)
                val nextLineDesc = lines.getOrNull(idx + 1)?.takeIf {
                    !it.startsWith("** Weight", ignoreCase = true) && !scpOcrLineRegex.containsMatchIn(it) && !it.startsWith("QTY", ignoreCase = true)
                }.orEmpty()
                val desc = listOf(m.groupValues[2].trim(), nextLineDesc).filter { it.isNotBlank() }.joinToString(" ")
                val um = m.groupValues[3].uppercase(Locale.US)
                val qty = m.groupValues[5].toDoubleOrNull() ?: m.groupValues[4].toDoubleOrNull() ?: 1.0
                val price = m.groupValues[6].toDoubleOrNull() ?: 0.0
                val ext = m.groupValues[7].toDoubleOrNull() ?: (qty * price)
                val weightWindow = lines.drop(idx + 1).take(3).joinToString(" ")
                val weightLbs = Regex("""Weight:\s*(\d+(?:\.\d+)?)\s*lbs""", RegexOption.IGNORE_CASE)
                    .find(weightWindow)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (price > 0.0) {
                    parsedItems += buildNormalizedLineItem(sku, desc, um, qty, price, ext, weightLbs)
                }
            }
        }

        // 2) Fallback: generic "Chemical Name ... $price" line parsing
        if (parsedItems.isEmpty()) {
            val genericPriceRegex = Regex("""\$?\s*(\d+\.\d{2})\b""")
            for (line in lines) {
                val type = ChemicalInventoryDeductionEngine.classifyChemicalType(line, "")
                val isSurfaceMagic = line.contains("surface magic", ignoreCase = true) || line.contains("jck-50-806", ignoreCase = true)
                if (type == null && !isSurfaceMagic) continue
                val prices = genericPriceRegex.findAll(line).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
                val price = prices.firstOrNull { it > 0.0 } ?: continue
                val um = detectUnitFromText(line)
                val qty = Regex("""\b(\d+)\s*(?:x|jug|cs|case|bag|btl|gal|pail|bkt)\b""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                parsedItems += buildNormalizedLineItem("", line, um, qty, price, price * qty, null)
            }
        }

        if (parsedItems.isEmpty()) return null
        return ParsedSupplierInvoice(
            invoiceNumber = invoiceNumber,
            invoiceDate = invoiceDate,
            vendorName = vendorName,
            merchandiseTotal = merchTotal,
            salesTax = salesTax,
            taxRate = taxRate,
            lineItems = parsedItems,
            sourceLabel = sourceLabel
        )
    }

    /**
     * Parses ordered PDF text tokens extracted from SCP Distributors / PoolCorp invoices.
     */
    fun parseInvoiceTokens(tokens: List<String>, sourceLabel: String = "Uploaded PDF"): ParsedSupplierInvoice? {
        if (tokens.isEmpty()) return null
        val joined = tokens.joinToString(" ")
        val invoiceNumber = Regex("""Inv#:\s*([A-Z0-9-]{4,20})""", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)
            ?: tokens.firstOrNull { Regex("""^(?:T?\d{6,9})$""").matches(it) }
            ?: "INV-${System.currentTimeMillis() % 100000}"
        val invoiceDate = Regex("""Invoice Date:\s*(\d{2}/\d{2}/\d{2,4})""", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)
            ?: tokens.firstOrNull { Regex("""^\d{2}/\d{2}/\d{2,4}$""").matches(it) }.orEmpty()
        val vendorName = when {
            joined.contains("SCP DIST", ignoreCase = true) || joined.contains("NPT DIST", ignoreCase = true) -> "SCP Distributors LLC"
            joined.contains("HERITAGE", ignoreCase = true) -> "Heritage Pool Supply"
            joined.contains("LESLIE", ignoreCase = true) -> "Leslie's Pool Supplies"
            else -> "Pool Chemical Supplier"
        }

        val (merchTotal, salesTax, taxRate) = extractInvoiceTotals(joined)
        val skuRegex = Regex("""^[A-Z]{2,4}-\d{2}-\d{3,5}$""")
        val validUms = setOf("JUG", "CS", "CASE", "BAG", "BTL", "GAL", "EA", "PAIL", "BKT", "DRUM", "LB", "LBS", "QT")
        val items = mutableListOf<ParsedInvoiceLineItem>()

        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i].trim()
            if (skuRegex.matches(tok)) {
                // Collect window until the next SKU token (max 28 tokens)
                val endIdx = ((i + 1) until minOf(tokens.size, i + 28))
                    .firstOrNull { skuRegex.matches(tokens[it].trim()) }
                    ?: minOf(tokens.size, i + 28)
                val window = tokens.subList(i + 1, endIdx)

                val umIdx = window.indexOfFirst { it.uppercase(Locale.US) in validUms }
                val um = if (umIdx >= 0) window[umIdx].uppercase(Locale.US) else "EA"
                val qty = if (umIdx > 0) window[umIdx - 1].toDoubleOrNull() ?: 1.0 else 1.0

                // In SCP PDF streams: SKU | openQty | UM | shpQty | boQty | unitPrice | extension | desc1 | ...
                val decimals = window.drop((umIdx + 1).coerceAtLeast(0))
                    .take(8)
                    .mapNotNull { t ->
                        if (Regex("""^\d+\.\d{2}$""").matches(t)) t.toDoubleOrNull() else null
                    }
                val rawPrice = decimals.firstOrNull { it > 0.0 } ?: 0.0
                val extension = decimals.getOrNull(1) ?: (rawPrice * qty)

                val descParts = window.filter { t ->
                    t.length >= 3 &&
                        !Regex("""^\d+(?:\.\d+)?$""").matches(t) &&
                        t.uppercase(Locale.US) !in validUms &&
                        !t.startsWith("** Weight", ignoreCase = true) &&
                        !t.equals("QTY", ignoreCase = true) &&
                        !t.equals("U/M", ignoreCase = true) &&
                        !t.equals("HM", ignoreCase = true) &&
                        !t.equals("PROPER SHIPPING NAME", ignoreCase = true) &&
                        !t.equals("HAZ CLASS", ignoreCase = true) &&
                        !t.equals("UN ID#", ignoreCase = true) &&
                        !t.equals("PACKING GROUP", ignoreCase = true) &&
                        !t.equals("LBS", ignoreCase = true) &&
                        !t.equals("ERG", ignoreCase = true) &&
                        !t.startsWith("UN1", ignoreCase = true) &&
                        !t.startsWith("Not Regulated", ignoreCase = true)
                }.take(3)

                val weightStr = window.firstOrNull { it.contains("Weight:", ignoreCase = true) }.orEmpty()
                val weightLbs = Regex("""Weight:\s*(\d+(?:\.\d+)?)\s*lbs""", RegexOption.IGNORE_CASE)
                    .find(weightStr)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

                if (rawPrice > 0.0) {
                    items += buildNormalizedLineItem(
                        sku = tok.uppercase(Locale.US),
                        description = descParts.joinToString(" ").ifBlank { tok },
                        invoiceUnit = um,
                        quantityPurchased = qty,
                        rawInvoiceUnitPrice = rawPrice,
                        extensionTotal = extension,
                        totalWeightLbs = weightLbs
                    )
                }
                i = endIdx
            } else {
                i++
            }
        }

        if (items.isEmpty()) {
            return parsePlainTextInvoice(tokens.joinToString("\n"), sourceLabel)
        }

        return ParsedSupplierInvoice(
            invoiceNumber = invoiceNumber,
            invoiceDate = invoiceDate,
            vendorName = vendorName,
            merchandiseTotal = merchTotal,
            salesTax = salesTax,
            taxRate = taxRate,
            lineItems = items,
            sourceLabel = sourceLabel
        )
    }

    private fun extractInvoiceTotals(text: String): Triple<Double, Double, Double> {
        // SCP layout: INVOICE TOTAL 54.46 0.00 0.00 4.08 0.00 0.00 58.54 0.00
        val scpTotalsRegex = Regex(
            """INVOICE\s+TOTAL\s+(\d+\.\d{2})\s+\d+\.\d{2}\s+\d+\.\d{2}\s+(\d+\.\d{2})""",
            RegexOption.IGNORE_CASE
        )
        val m = scpTotalsRegex.find(text)
        if (m != null) {
            val merch = m.groupValues[1].toDoubleOrNull() ?: 0.0
            val tax = m.groupValues[2].toDoubleOrNull() ?: 0.0
            val rate = if (merch > 0.0 && tax > 0.0) {
                // Round to nearest 0.1% (e.g. 7.49% -> 7.5%)
                kotlin.math.round((tax / merch) * 1000.0) / 1000.0
            } else 0.0
            return Triple(merch, tax, rate)
        }
        val taxMatch = Regex("""(?:SALES\s+)?TAX\s*:?\s*\$?(\d+\.\d{2})""", RegexOption.IGNORE_CASE).find(text)
        val subMatch = Regex("""(?:MERCHANDISE\s+TOTAL|SUBTOTAL)\s*:?\s*\$?(\d+\.\d{2})""", RegexOption.IGNORE_CASE).find(text)
        val merch = subMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val tax = taxMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val rate = if (merch > 0.0 && tax > 0.0) {
            kotlin.math.round((tax / merch) * 1000.0) / 1000.0
        } else {
            DEFAULT_FL_TAX_RATE
        }
        return Triple(merch, tax, rate)
    }

    private fun detectUnitFromText(text: String): String {
        val upper = text.uppercase(Locale.US)
        return when {
            upper.contains("4/CS") || upper.contains(" CASE") || upper.contains(" CS ") -> "CS"
            upper.contains("JUG") -> "JUG"
            upper.contains("BAG") || upper.contains("40#") || upper.contains("50#") -> "BAG"
            upper.contains("BTL") || upper.contains("BOTTLE") -> "BTL"
            upper.contains("PAIL") || upper.contains("BUCKET") -> "PAIL"
            upper.contains("GAL") -> "GAL"
            else -> "EA"
        }
    }

    fun buildNormalizedLineItem(
        sku: String,
        description: String,
        invoiceUnit: String,
        quantityPurchased: Double,
        rawInvoiceUnitPrice: Double,
        extensionTotal: Double,
        totalWeightLbs: Double?
    ): ParsedInvoiceLineItem {
        val skuUp = sku.uppercase(Locale.US)
        val descUp = description.uppercase(Locale.US)
        val umUp = invoiceUnit.uppercase(Locale.US)
        val weightPerUnit = if (totalWeightLbs != null && quantityPurchased > 0.0) {
            totalWeightLbs / quantityPurchased
        } else null

        // Determine chemical classification
        val type = when {
            skuUp == "AAA-50-1010" || descUp.contains("SOD HYPO") || descUp.contains("BULK CHLORINE") ->
                ServiceChemicalType.LIQUID_CHLORINE
            skuUp == "AAA-50-8602" || descUp.contains("MURIATIC") || descUp.contains("HYDROCHLORIC") ->
                ServiceChemicalType.MURIATIC_ACID
            skuUp == "AAA-50-3460" || descUp.contains("POOL SALT") || descUp.contains("SOLAR SALT") ->
                ServiceChemicalType.SALT
            skuUp == "JCK-50-806" || descUp.contains("SURFACE MAGIC") -> null
            else -> ChemicalInventoryDeductionEngine.classifyChemicalType(description, "")
        }

        // Determine exact container size -> inventory unit conversion
        val (invUnit, unitsPerInvoiceUnit, defaultName, defaultCat, defaultReorder) = when {
            type == ServiceChemicalType.LIQUID_CHLORINE -> {
                val galPerUnit = when {
                    umUp == "CS" || umUp == "CASE" -> {
                        Regex("""(\d+)\s*/\s*CS""", RegexOption.IGNORE_CASE).find(descUp)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 4.0
                    }
                    umUp == "JUG" -> when {
                        descUp.contains("5 GAL") || (weightPerUnit != null && weightPerUnit in 44.0..58.0) -> 5.0
                        skuUp == "AAA-50-1010" || descUp.contains("2.5") || (weightPerUnit != null && weightPerUnit in 21.0..28.0) -> 2.5
                        else -> 1.0
                    }
                    else -> 1.0
                }
                Tuple5("Gallons", galPerUnit, "Liquid Chlorine (12.5%)", "Sanitizer", 4.0)
            }
            type == ServiceChemicalType.MURIATIC_ACID -> {
                val galPerUnit = when {
                    umUp == "CS" || umUp == "CASE" -> {
                        Regex("""(\d+)\s*/\s*CS""", RegexOption.IGNORE_CASE).find(descUp)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                            ?: if (weightPerUnit != null && weightPerUnit in 34.0..46.0) 4.0 else 4.0
                    }
                    umUp == "JUG" && weightPerUnit != null && weightPerUnit in 20.0..28.0 -> 2.5
                    else -> 1.0
                }
                Tuple5("Gallons", galPerUnit, "31.45% Muriatic Acid", "pH Balancer", 2.0)
            }
            type == ServiceChemicalType.SALT -> {
                val bagLbs = Regex("""(\d+)\s*(?:#|LB)""", RegexOption.IGNORE_CASE)
                    .find(descUp)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 40
                Tuple5("Bags (${bagLbs}lb)", 1.0, "Pure Pool Solar Salt", "Salt", 2.0)
            }
            type == ServiceChemicalType.TRICHLOR_TABS -> {
                val lbsPerContainer = Regex("""(\d+)\s*(?:#|LB)""", RegexOption.IGNORE_CASE)
                    .find(descUp)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 50.0
                // Standard 3" trichlor tablet is ~8 oz (0.5 lb) -> 2 tabs per lb
                val tabsPerContainer = if (umUp in setOf("PAIL", "BKT", "BUCKET", "DRUM", "CS")) lbsPerContainer * 2.0 else 1.0
                Tuple5("Tabs", tabsPerContainer, "3\" Trichlor Tablets", "Sanitizer", 25.0)
            }
            type == ServiceChemicalType.SHOCK -> {
                val lbsPerUnit = Regex("""(\d+(?:\.\d+)?)\s*(?:#|LB)""", RegexOption.IGNORE_CASE)
                    .find(descUp)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                Tuple5("Lbs", lbsPerUnit, "Cal-Hypo 73% Shock", "Shock", 5.0)
            }
            type == ServiceChemicalType.BAKING_SODA -> {
                val lbsPerUnit = Regex("""(\d+(?:\.\d+)?)\s*(?:#|LB)""", RegexOption.IGNORE_CASE)
                    .find(descUp)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: if (umUp == "BAG") 50.0 else 1.0
                Tuple5("Lbs", lbsPerUnit, "Sodium Bicarbonate", "Alkalinity", 8.0)
            }
            type == ServiceChemicalType.ALGAECIDE -> {
                val qtPerUnit = when {
                    umUp == "GAL" -> 4.0
                    umUp == "CS" -> 12.0
                    else -> 1.0
                }
                Tuple5("Quarts", qtPerUnit, "60% Poly Algaecide", "Specialty", 1.0)
            }
            skuUp == "JCK-50-806" || descUp.contains("SURFACE MAGIC") -> {
                Tuple5("Bottle (2oz)", 1.0, "Surface Magic Cleaner (2oz)", "Specialty", 2.0)
            }
            else -> {
                val niceName = description.trim().take(48).ifBlank { sku.ifBlank { "Pool Chemical" } }
                val niceUnit = when (umUp) {
                    "BTL" -> "Bottles"
                    "BAG" -> "Bags"
                    "GAL" -> "Gallons"
                    "QT" -> "Quarts"
                    else -> umUp.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
                }
                Tuple5(niceUnit, 1.0, niceName, "Specialty", 2.0)
            }
        }

        val normalizedPreTax = ChemicalInventoryDeductionEngine.round2(
            rawInvoiceUnitPrice / unitsPerInvoiceUnit.coerceAtLeast(0.01)
        )

        return ParsedInvoiceLineItem(
            sku = skuUp,
            description = description.trim(),
            invoiceUnit = umUp,
            quantityPurchased = quantityPurchased,
            rawInvoiceUnitPrice = ChemicalInventoryDeductionEngine.round2(rawInvoiceUnitPrice),
            extensionTotal = ChemicalInventoryDeductionEngine.round2(extensionTotal),
            totalWeightLbs = totalWeightLbs,
            serviceChemicalType = type,
            inventoryUnit = invUnit,
            inventoryUnitsPerInvoiceUnit = unitsPerInvoiceUnit,
            normalizedUnitCostPreTax = normalizedPreTax,
            defaultInventoryName = defaultName,
            defaultCategory = defaultCat,
            defaultReorderThreshold = defaultReorder
        )
    }

    /**
     * Converts a normalized line-item unit cost into the exact unit used by an existing inventory SKU
     * (for example, `$6.60/Bag (40lb)` becomes `$0.17/Lb` if a truck tracks salt in `Lbs`, or `$1.97/Gal` becomes `$0.49/Quart`).
     */
    fun convertInvoiceLineCostForInventoryUnit(
        line: ParsedInvoiceLineItem,
        targetInventoryUnit: String,
        includeTax: Boolean,
        taxRate: Double
    ): Double {
        val baseCost = line.effectiveUnitCost(includeTax, taxRate)
        val u = targetInventoryUnit.lowercase(Locale.US)
        val srcU = line.inventoryUnit.lowercase(Locale.US)
        if (u == srcU) return baseCost

        return when (line.serviceChemicalType) {
            ServiceChemicalType.LIQUID_CHLORINE, ServiceChemicalType.MURIATIC_ACID -> when {
                u.contains("oz") -> ChemicalInventoryDeductionEngine.round2(baseCost / 128.0)
                u.contains("qt") || u.contains("quart") -> ChemicalInventoryDeductionEngine.round2(baseCost / 4.0)
                u.contains("jug") -> ChemicalInventoryDeductionEngine.round2(baseCost * 2.5)
                else -> baseCost
            }
            ServiceChemicalType.SALT -> when {
                u.contains("bag") -> baseCost
                u.contains("lb") -> ChemicalInventoryDeductionEngine.round2(baseCost / 40.0)
                else -> baseCost
            }
            ServiceChemicalType.ALGAECIDE -> when {
                u.contains("gal") -> ChemicalInventoryDeductionEngine.round2(baseCost * 4.0)
                u.contains("oz") -> ChemicalInventoryDeductionEngine.round2(baseCost / 32.0)
                else -> baseCost
            }
            ServiceChemicalType.TRICHLOR_TABS -> when {
                u.contains("lb") -> ChemicalInventoryDeductionEngine.round2(baseCost * 2.0)
                u.contains("bucket") || u.contains("pail") -> ChemicalInventoryDeductionEngine.round2(baseCost * 100.0)
                else -> baseCost
            }
            ServiceChemicalType.BAKING_SODA, ServiceChemicalType.SHOCK -> when {
                u.contains("bag") -> {
                    val lbs = Regex("""(\d+(?:\.\d+)?)\s*lb""", RegexOption.IGNORE_CASE)
                        .find(u)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 50.0
                    ChemicalInventoryDeductionEngine.round2(baseCost * lbs)
                }
                u.contains("oz") -> ChemicalInventoryDeductionEngine.round2(baseCost / 16.0)
                else -> baseCost
            }
            null -> baseCost
        }
    }

    /**
     * Applies parsed supplier invoice prices across all matching trucks/locations in inventory.
     * Optionally adds newly purchased quantities to `restockLocation` and creates missing specialty SKUs (such as Surface Magic Cleaner).
     */
    fun applyInvoicePricesToInventory(
        lineItems: List<ParsedInvoiceLineItem>,
        existingInventory: List<ChemicalEntity>,
        tenantId: String,
        includeTax: Boolean = false,
        taxRate: Double = DEFAULT_FL_TAX_RATE,
        onlyOverwriteLegacyDefaults: Boolean = false,
        addPurchasedQtyToLocation: String? = null,
        createMissingSkusAtLocation: String? = "Truck #1",
        nowMillis: Long = System.currentTimeMillis()
    ): InvoicePriceApplicationResult {
        val updatedById = linkedMapOf<String, ChemicalEntity>()
        val created = mutableListOf<ChemicalEntity>()
        var matchedLines = 0

        for (line in lineItems) {
            val matchingExisting = existingInventory.filter { chem ->
                val chemType = ChemicalInventoryDeductionEngine.classifyChemicalType(chem.name, chem.category)
                when {
                    line.serviceChemicalType != null && chemType == line.serviceChemicalType -> true
                    line.sku.equals("JCK-50-806", ignoreCase = true) && chem.name.contains("surface magic", ignoreCase = true) -> true
                    line.serviceChemicalType == null && chem.name.equals(line.defaultInventoryName, ignoreCase = true) -> true
                    else -> false
                }
            }

            val cleanRestockLoc = addPurchasedQtyToLocation?.trim().orEmpty()
            if (matchingExisting.isNotEmpty()) {
                matchedLines++
                val exactTruckMatch = if (cleanRestockLoc.isNotBlank()) {
                    matchingExisting.firstOrNull {
                        it.location.trim().equals(cleanRestockLoc, ignoreCase = true)
                    }
                } else null

                for (orig in matchingExisting) {
                    val current = updatedById[orig.id] ?: orig
                    val newCost = convertInvoiceLineCostForInventoryUnit(line, current.unit, includeTax, taxRate)
                    val shouldUpdatePrice = if (!onlyOverwriteLegacyDefaults) {
                        abs(current.unitCost - newCost) >= 0.005
                    } else {
                        val legacySet = line.serviceChemicalType?.let { LEGACY_PLACEHOLDER_COSTS[it] } ?: setOf(0.0)
                        current.unitCost <= 0.0 || legacySet.any { abs(current.unitCost - it) < 0.02 }
                    }
                    val addedQty = if (exactTruckMatch != null && exactTruckMatch.id == current.id) {
                        line.purchasedInventoryQuantity()
                    } else 0.0
                    if (shouldUpdatePrice || addedQty > 0.0) {
                        val effectiveRestocked = if (onlyOverwriteLegacyDefaults && addedQty <= 0.0) {
                            current.lastRestocked
                        } else {
                            maxOf(nowMillis, current.lastRestocked + 1L)
                        }
                        updatedById[current.id] = current.copy(
                            unitCost = if (shouldUpdatePrice) newCost else current.unitCost,
                            quantity = ChemicalInventoryDeductionEngine.round2(current.quantity + addedQty),
                            lastRestocked = effectiveRestocked
                        )
                    }
                }

                // If user targeted a specific truck that does not yet have this SKU, create it directly on that truck
                if (cleanRestockLoc.isNotBlank() && exactTruckMatch == null) {
                    val truckSlug = cleanRestockLoc.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "truck" }
                    val itemSlug = (line.sku.ifBlank { line.defaultInventoryName })
                        .lowercase(Locale.US)
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .take(24)
                    val donor = matchingExisting.first()
                    val targetUnit = donor.unit.ifBlank { line.inventoryUnit }
                    val targetCost = convertInvoiceLineCostForInventoryUnit(line, targetUnit, includeTax, taxRate)
                    val targetQty = if (targetUnit.equals(line.inventoryUnit, ignoreCase = true)) {
                        line.purchasedInventoryQuantity()
                    } else {
                        // Convert purchased inventory quantity if donor uses a different unit
                        line.purchasedInventoryQuantity()
                    }
                    created += ChemicalEntity(
                        id = "chem_${truckSlug}_${itemSlug}",
                        name = donor.name.ifBlank { line.defaultInventoryName },
                        category = donor.category.ifBlank { line.defaultCategory },
                        quantity = targetQty.coerceAtLeast(0.0),
                        unit = targetUnit,
                        reorderThreshold = donor.reorderThreshold.takeIf { it > 0.0 } ?: line.defaultReorderThreshold,
                        location = cleanRestockLoc,
                        unitCost = targetCost,
                        tenantId = tenantId,
                        lastRestocked = nowMillis
                    )
                }
            } else if (cleanRestockLoc.isNotBlank() || !createMissingSkusAtLocation.isNullOrBlank()) {
                matchedLines++
                val targetLoc = cleanRestockLoc.ifBlank { createMissingSkusAtLocation.orEmpty() }
                val truckSlug = targetLoc.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "truck" }
                val slug = (line.sku.ifBlank { line.defaultInventoryName })
                    .lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .take(24)
                val initialQty = if (cleanRestockLoc.isNotBlank()) {
                    line.purchasedInventoryQuantity()
                } else {
                    line.purchasedInventoryQuantity().coerceAtLeast(1.0)
                }
                created += ChemicalEntity(
                    id = "chem_${truckSlug}_$slug",
                    name = line.defaultInventoryName,
                    category = line.defaultCategory,
                    quantity = initialQty,
                    unit = line.inventoryUnit,
                    reorderThreshold = line.defaultReorderThreshold,
                    location = targetLoc,
                    unitCost = line.effectiveUnitCost(includeTax, taxRate),
                    tenantId = tenantId,
                    lastRestocked = nowMillis
                )
            }
        }

        return InvoicePriceApplicationResult(
            updatedChemicals = updatedById.values.toList(),
            newlyCreatedChemicals = created,
            matchedLineCount = matchedLines
        )
    }

    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
