package com.example.data.model

import org.json.JSONObject
import java.util.Locale

/**
 * Company-wide chemical dosing units, increment steps, and target balance parameters.
 * Admin/Owner can configure these variables, and they are automatically synchronized
 * to all technician devices via Firebase Firestore and local persistent storage.
 */
data class CompanyChemicalParameters(
    // Preferred measurement units
    val liquidChlorineUnit: String = "gal", // "gal" (Gallons), "qt" (Quarts), "oz" (Fluid Ounces)
    val muriaticAcidUnit: String = "gal",    // "gal" (Gallons), "qt" (Quarts), "oz" (Fluid Ounces)
    val shockUnit: String = "lbs",           // "lbs" (Pounds), "bags" (1-lb Bags)
    val saltUnit: String = "bags",           // "bags" (40-lb Bags), "lbs" (Pounds)
    val bakingSodaUnit: String = "lbs",      // "lbs" (Pounds), "oz" (Ounces)
    val algaecideUnit: String = "oz",        // "oz" (Fluid Ounces), "qt" (Quarts)

    // Increment / Decrement step sizes for mobile technicians
    val chlorineStepGal: Double = 0.25,      // 0.25 gal, 0.5 gal, 1.0 gal
    val chlorineStepOz: Double = 16.0,       // 16 oz, 32 oz
    val acidStepGal: Double = 0.25,          // 0.25 gal, 0.5 gal, 1.0 gal
    val acidStepOz: Double = 8.0,            // 8 oz, 16 oz
    val shockStepLbs: Double = 1.0,          // 1.0 lb / 1 bag
    val saltStepBags: Double = 1.0,          // 1 bag (40 lbs)
    val bakingSodaStepLbs: Double = 1.0,     // 1.0 lb

    // Target chemistry baseline parameters
    val targetChlorine: Double = 3.0,        // Default 3.0 ppm (ideal 2.0 - 4.5)
    val targetPh: Double = 7.4,              // Default 7.4 pH (ideal 7.2 - 7.6)
    val targetAlkalinity: Int = 100,         // Default 100 ppm (ideal 80 - 120)
    val targetSalt: Int = 3200,              // Default 3200 ppm (ideal 2700 - 3600)
    val targetCya: Int = 50,                 // Default 50 ppm (ideal 30 - 70)

    // Salt bag weight reference
    val saltBagWeightLbs: Int = 40,

    // Audit metadata (0L indicates an unedited default so real user edits always win sync)
    val updatedBy: String = "Robert Offenbacker",
    val lastUpdatedTimestamp: Long = 0L
) {

    // ==================== FORMATTERS ====================

    fun formatGallonsFraction(gal: Double): String {
        if (gal <= 0.0) return "0 gal"
        val whole = gal.toInt()
        val frac = gal - whole
        val fracStr = when {
            Math.abs(frac - 0.25) < 0.06 -> "¼"
            Math.abs(frac - 0.50) < 0.06 -> "½"
            Math.abs(frac - 0.75) < 0.06 -> "¾"
            Math.abs(frac - 0.33) < 0.06 -> "⅓"
            Math.abs(frac - 0.67) < 0.06 -> "⅔"
            else -> ""
        }
        return when {
            whole == 0 && fracStr.isNotEmpty() -> "$fracStr gal"
            whole > 0 && fracStr.isNotEmpty() -> "$whole $fracStr gal"
            whole > 0 && fracStr.isEmpty() && frac < 0.06 -> "$whole gal"
            else -> String.format(Locale.US, "%.2f gal", gal).replace(".00", "")
        }
    }

    fun formatLiquidChlorine(oz: Double): String {
        if (oz <= 0.0) return "0 ${unitDisplayName(liquidChlorineUnit)}"
        return when (liquidChlorineUnit.lowercase(Locale.US)) {
            "gal" -> formatGallonsFraction(oz / 128.0)
            "qt" -> {
                val qt = oz / 32.0
                if (qt % 1.0 == 0.0) "${qt.toInt()} qt"
                else String.format(Locale.US, "%.1f qt", qt)
            }
            else -> "${oz.toInt()} fl oz"
        }
    }

    fun formatLiquidChlorineWithDetail(oz: Double): Pair<String, String> {
        val primary = formatLiquidChlorine(oz)
        val secondary = when (liquidChlorineUnit.lowercase(Locale.US)) {
            "gal" -> "(${oz.toInt()} fl oz)"
            "qt" -> "(${oz.toInt()} fl oz)"
            else -> "(${formatGallonsFraction(oz / 128.0)})"
        }
        return primary to secondary
    }

    fun formatMuriaticAcid(oz: Double): String {
        if (oz <= 0.0) return "0 ${unitDisplayName(muriaticAcidUnit)}"
        return when (muriaticAcidUnit.lowercase(Locale.US)) {
            "gal" -> formatGallonsFraction(oz / 128.0)
            "qt" -> {
                val qt = oz / 32.0
                if (qt % 1.0 == 0.0) "${qt.toInt()} qt"
                else String.format(Locale.US, "%.1f qt", qt)
            }
            else -> "${oz.toInt()} fl oz"
        }
    }

    val preferredLiquidUnit: String get() = liquidChlorineUnit
    val gallonsStepFraction: Double get() = chlorineStepGal

    fun formatMuriaticAcidWithDetail(oz: Double): Pair<String, String> {
        val primary = formatMuriaticAcid(oz)
        val secondary = when (muriaticAcidUnit.lowercase(Locale.US)) {
            "gal" -> "(${oz.toInt()} fl oz)"
            "qt" -> "(${oz.toInt()} fl oz)"
            else -> "(${formatGallonsFraction(oz / 128.0)})"
        }
        return primary to secondary
    }

    fun formatShock(lbs: Double): String {
        if (lbs <= 0.0) return "0 ${unitDisplayName(shockUnit)}"
        return when (shockUnit.lowercase(Locale.US)) {
            "bags" -> {
                val bags = lbs.toInt()
                if (bags == 1) "1 bag (1 lb)" else "$bags bags"
            }
            else -> {
                if (lbs % 1.0 == 0.0) "${lbs.toInt()} lbs"
                else String.format(Locale.US, "%.1f lbs", lbs)
            }
        }
    }

    fun formatSalt(lbs: Double): String {
        if (lbs <= 0.0) return "0 ${unitDisplayName(saltUnit)}"
        return when (saltUnit.lowercase(Locale.US)) {
            "bags" -> {
                val bags = (lbs / saltBagWeightLbs).toInt()
                if (bags == 1) "1 bag (40 lbs)" else "$bags bags"
            }
            else -> {
                if (lbs % 1.0 == 0.0) "${lbs.toInt()} lbs"
                else String.format(Locale.US, "%.1f lbs", lbs)
            }
        }
    }

    fun formatBakingSoda(lbs: Double): String {
        if (lbs <= 0.0) return "0 lbs"
        return if (lbs % 1.0 == 0.0) "${lbs.toInt()} lbs"
        else String.format(Locale.US, "%.1f lbs", lbs)
    }

    private fun unitDisplayName(unit: String): String {
        return when (unit.lowercase(Locale.US)) {
            "gal" -> "gal"
            "qt" -> "qt"
            "bags" -> "bags"
            "lbs" -> "lbs"
            else -> "fl oz"
        }
    }

    // ==================== STEP ARITHMETIC ====================

    fun nextChlorineUp(currentOz: Double): Double {
        val stepOz = if (liquidChlorineUnit.equals("gal", ignoreCase = true)) {
            chlorineStepGal * 128.0
        } else if (liquidChlorineUnit.equals("qt", ignoreCase = true)) {
            32.0
        } else {
            chlorineStepOz
        }
        return currentOz + stepOz
    }

    fun nextChlorineDown(currentOz: Double): Double {
        val stepOz = if (liquidChlorineUnit.equals("gal", ignoreCase = true)) {
            chlorineStepGal * 128.0
        } else if (liquidChlorineUnit.equals("qt", ignoreCase = true)) {
            32.0
        } else {
            chlorineStepOz
        }
        return maxOf(0.0, currentOz - stepOz)
    }

    fun nextAcidUp(currentOz: Double): Double {
        val stepOz = if (muriaticAcidUnit.equals("gal", ignoreCase = true)) {
            acidStepGal * 128.0
        } else if (muriaticAcidUnit.equals("qt", ignoreCase = true)) {
            32.0
        } else {
            acidStepOz
        }
        return currentOz + stepOz
    }

    fun nextAcidDown(currentOz: Double): Double {
        val stepOz = if (muriaticAcidUnit.equals("gal", ignoreCase = true)) {
            acidStepGal * 128.0
        } else if (muriaticAcidUnit.equals("qt", ignoreCase = true)) {
            32.0
        } else {
            acidStepOz
        }
        return maxOf(0.0, currentOz - stepOz)
    }

    fun nextShockUp(currentLbs: Double): Double {
        return currentLbs + shockStepLbs
    }

    fun nextShockDown(currentLbs: Double): Double {
        return maxOf(0.0, currentLbs - shockStepLbs)
    }

    fun nextSaltUp(currentLbs: Double): Double {
        val stepLbs = if (saltUnit.equals("bags", ignoreCase = true)) {
            saltStepBags * saltBagWeightLbs
        } else {
            10.0
        }
        return currentLbs + stepLbs
    }

    fun nextSaltDown(currentLbs: Double): Double {
        val stepLbs = if (saltUnit.equals("bags", ignoreCase = true)) {
            saltStepBags * saltBagWeightLbs
        } else {
            10.0
        }
        return maxOf(0.0, currentLbs - stepLbs)
    }

    fun nextBakingSodaUp(currentLbs: Double): Double {
        return currentLbs + bakingSodaStepLbs
    }

    fun nextBakingSodaDown(currentLbs: Double): Double {
        return maxOf(0.0, currentLbs - bakingSodaStepLbs)
    }

    // ==================== JSON & FIRESTORE SERIALIZATION ====================

    fun toJson(): String {
        val json = JSONObject()
        json.put("liquidChlorineUnit", liquidChlorineUnit)
        json.put("muriaticAcidUnit", muriaticAcidUnit)
        json.put("shockUnit", shockUnit)
        json.put("saltUnit", saltUnit)
        json.put("bakingSodaUnit", bakingSodaUnit)
        json.put("algaecideUnit", algaecideUnit)
        json.put("chlorineStepGal", chlorineStepGal)
        json.put("chlorineStepOz", chlorineStepOz)
        json.put("acidStepGal", acidStepGal)
        json.put("acidStepOz", acidStepOz)
        json.put("shockStepLbs", shockStepLbs)
        json.put("saltStepBags", saltStepBags)
        json.put("bakingSodaStepLbs", bakingSodaStepLbs)
        json.put("targetChlorine", targetChlorine)
        json.put("targetPh", targetPh)
        json.put("targetAlkalinity", targetAlkalinity)
        json.put("targetSalt", targetSalt)
        json.put("targetCya", targetCya)
        json.put("saltBagWeightLbs", saltBagWeightLbs)
        json.put("updatedBy", updatedBy)
        json.put("lastUpdatedTimestamp", lastUpdatedTimestamp)
        return json.toString()
    }

    fun toMap(): Map<String, Any> {
        val safeTargetCl = (targetChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 20.0)
        val safeTargetPh = (targetPh.takeIf { it.isFinite() } ?: 7.4).coerceIn(5.0, 9.0)
        val safeTargetAlk = targetAlkalinity.coerceIn(0, 500)
        val safeTargetSalt = targetSalt.coerceIn(0, 10000)
        val safeTargetCya = targetCya.coerceIn(0, 300)
        val safeSaltBagLbs = saltBagWeightLbs.coerceIn(1, 200)
        return mapOf(
            "liquidChlorineUnit" to liquidChlorineUnit.trim().take(16).ifBlank { "gal" },
            "muriaticAcidUnit" to muriaticAcidUnit.trim().take(16).ifBlank { "gal" },
            "shockUnit" to shockUnit.trim().take(16).ifBlank { "lbs" },
            "saltUnit" to saltUnit.trim().take(16).ifBlank { "bags" },
            "bakingSodaUnit" to bakingSodaUnit.trim().take(16).ifBlank { "lbs" },
            "algaecideUnit" to algaecideUnit.trim().take(16).ifBlank { "oz" },
            "chlorineStepGal" to (chlorineStepGal.takeIf { it.isFinite() && it > 0.0 } ?: 0.25),
            "chlorineStepOz" to (chlorineStepOz.takeIf { it.isFinite() && it > 0.0 } ?: 16.0),
            "acidStepGal" to (acidStepGal.takeIf { it.isFinite() && it > 0.0 } ?: 0.25),
            "acidStepOz" to (acidStepOz.takeIf { it.isFinite() && it > 0.0 } ?: 8.0),
            "shockStepLbs" to (shockStepLbs.takeIf { it.isFinite() && it > 0.0 } ?: 1.0),
            "saltStepBags" to (saltStepBags.takeIf { it.isFinite() && it > 0.0 } ?: 1.0),
            "bakingSodaStepLbs" to (bakingSodaStepLbs.takeIf { it.isFinite() && it > 0.0 } ?: 1.0),
            "targetChlorine" to safeTargetCl,
            "targetPh" to safeTargetPh,
            "targetAlkalinity" to safeTargetAlk,
            "targetSalt" to safeTargetSalt,
            "targetCya" to safeTargetCya,
            "saltBagWeightLbs" to safeSaltBagLbs,
            "updatedBy" to updatedBy.trim().take(120).ifBlank { "Robert Offenbacker" },
            "lastUpdatedTimestamp" to lastUpdatedTimestamp.coerceAtLeast(0L)
        )
    }

    companion object {
        fun fromJson(jsonStr: String?): CompanyChemicalParameters {
            if (jsonStr.isNullOrBlank()) return CompanyChemicalParameters()
            return try {
                val json = JSONObject(jsonStr)
                CompanyChemicalParameters(
                    liquidChlorineUnit = json.optString("liquidChlorineUnit", "gal"),
                    muriaticAcidUnit = json.optString("muriaticAcidUnit", "gal"),
                    shockUnit = json.optString("shockUnit", "lbs"),
                    saltUnit = json.optString("saltUnit", "bags"),
                    bakingSodaUnit = json.optString("bakingSodaUnit", "lbs"),
                    algaecideUnit = json.optString("algaecideUnit", "oz"),
                    chlorineStepGal = json.optDouble("chlorineStepGal", 0.25),
                    chlorineStepOz = json.optDouble("chlorineStepOz", 16.0),
                    acidStepGal = json.optDouble("acidStepGal", 0.25),
                    acidStepOz = json.optDouble("acidStepOz", 8.0),
                    shockStepLbs = json.optDouble("shockStepLbs", 1.0),
                    saltStepBags = json.optDouble("saltStepBags", 1.0),
                    bakingSodaStepLbs = json.optDouble("bakingSodaStepLbs", 1.0),
                    targetChlorine = json.optDouble("targetChlorine", 3.0),
                    targetPh = json.optDouble("targetPh", 7.4),
                    targetAlkalinity = json.optInt("targetAlkalinity", 100),
                    targetSalt = json.optInt("targetSalt", 3200),
                    targetCya = json.optInt("targetCya", 50),
                    saltBagWeightLbs = json.optInt("saltBagWeightLbs", 40),
                    updatedBy = json.optString("updatedBy", "Robert Offenbacker"),
                    lastUpdatedTimestamp = json.optLong("lastUpdatedTimestamp", 0L).coerceAtLeast(0L)
                )
            } catch (e: Exception) {
                CompanyChemicalParameters()
            }
        }

        fun fromMap(map: Map<String, Any?>): CompanyChemicalParameters {
            return CompanyChemicalParameters(
                liquidChlorineUnit = (map["liquidChlorineUnit"] as? String) ?: "gal",
                muriaticAcidUnit = (map["muriaticAcidUnit"] as? String) ?: "gal",
                shockUnit = (map["shockUnit"] as? String) ?: "lbs",
                saltUnit = (map["saltUnit"] as? String) ?: "bags",
                bakingSodaUnit = (map["bakingSodaUnit"] as? String) ?: "lbs",
                algaecideUnit = (map["algaecideUnit"] as? String) ?: "oz",
                chlorineStepGal = (map["chlorineStepGal"] as? Number)?.toDouble() ?: 0.25,
                chlorineStepOz = (map["chlorineStepOz"] as? Number)?.toDouble() ?: 16.0,
                acidStepGal = (map["acidStepGal"] as? Number)?.toDouble() ?: 0.25,
                acidStepOz = (map["acidStepOz"] as? Number)?.toDouble() ?: 8.0,
                shockStepLbs = (map["shockStepLbs"] as? Number)?.toDouble() ?: 1.0,
                saltStepBags = (map["saltStepBags"] as? Number)?.toDouble() ?: 1.0,
                bakingSodaStepLbs = (map["bakingSodaStepLbs"] as? Number)?.toDouble() ?: 1.0,
                targetChlorine = (map["targetChlorine"] as? Number)?.toDouble() ?: 3.0,
                targetPh = (map["targetPh"] as? Number)?.toDouble() ?: 7.4,
                targetAlkalinity = (map["targetAlkalinity"] as? Number)?.toInt() ?: 100,
                targetSalt = (map["targetSalt"] as? Number)?.toInt() ?: 3200,
                targetCya = (map["targetCya"] as? Number)?.toInt() ?: 50,
                saltBagWeightLbs = (map["saltBagWeightLbs"] as? Number)?.toInt() ?: 40,
                updatedBy = (map["updatedBy"] as? String) ?: "Robert Offenbacker",
                lastUpdatedTimestamp = ((map["lastUpdatedTimestamp"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            )
        }
    }
}
