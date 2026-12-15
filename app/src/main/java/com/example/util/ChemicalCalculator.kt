package com.example.util

import com.example.data.model.CompanyChemicalParameters

data class ChemicalDosagePlan(
    val summary: String,
    val chlorineAdvice: String,
    val acidAdvice: String,
    val alkalinityAdvice: String,
    val saltAdvice: String,
    val isWaterBalanced: Boolean,
    val recommendedChlorineOz: Double = 0.0,
    val recommendedAcidOz: Double = 0.0,
    val recommendedBicarbLbs: Double = 0.0,
    val recommendedSaltLbs: Double = 0.0
) {
    val hasRecommendedDose: Boolean
        get() = recommendedChlorineOz > 0.0 ||
            recommendedAcidOz > 0.0 ||
            recommendedBicarbLbs > 0.0 ||
            recommendedSaltLbs > 0.0
}

enum class ChemLevelStatus {
    LOW,
    BALANCED,
    HIGH
}

object ChemicalCalculator {

    fun getChlorineStatus(freeChlorine: Double, target: Double = 3.0): ChemLevelStatus {
        val min = maxOf(1.5, target - 1.0)
        val max = target + 1.5
        return when {
            freeChlorine < min -> ChemLevelStatus.LOW
            freeChlorine > max -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getPhStatus(pH: Double, target: Double = 7.4): ChemLevelStatus {
        val min = maxOf(7.0, target - 0.2)
        val max = target + 0.25
        return when {
            pH < min -> ChemLevelStatus.LOW
            pH > max -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getAlkalinityStatus(alkalinity: Int, target: Int = 100): ChemLevelStatus {
        val min = maxOf(70, target - 20)
        val max = target + 25
        return when {
            alkalinity < min -> ChemLevelStatus.LOW
            alkalinity > max -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getSaltStatus(saltPpm: Int, target: Int = 3200): ChemLevelStatus {
        val min = maxOf(2500, target - 400)
        val max = target + 400
        return when {
            saltPpm < min -> ChemLevelStatus.LOW
            saltPpm > max -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    private fun roundToStep(value: Double, step: Double): Double {
        if (value <= 0.0) return 0.0
        val safeStep = step.coerceAtLeast(0.5)
        val snapped = kotlin.math.round(value / safeStep) * safeStep
        return maxOf(safeStep, snapped)
    }

    /**
     * Calculates recommended chemical additions based on pool gallons and current readings,
     * fully respecting company-wide parameters and units (e.g. Gallons vs Ounces).
     */
    fun calculateDosage(
        gallons: Int,
        freeChlorine: Double,
        pH: Double,
        alkalinity: Int,
        saltPpm: Int,
        isSaltwater: Boolean,
        parameters: CompanyChemicalParameters = CompanyChemicalParameters(),
        targetChlorine: Double = parameters.targetChlorine,
        targetPh: Double = parameters.targetPh,
        targetAlk: Int = parameters.targetAlkalinity,
        targetSalt: Int = parameters.targetSalt
    ): ChemicalDosagePlan {

        // 1. Chlorine dosage (10-12% Liquid Sodium Hypochlorite)
        // Rule of thumb: ~10.7 fl oz of 10% bleach raises 10,000 gal by 1 ppm
        val chlorineDelta = targetChlorine - freeChlorine
        var recChlorineOz = 0.0
        val chlorineAdvice = if (chlorineDelta > 0.3) {
            val ozNeeded = (chlorineDelta * (gallons / 10000.0) * 10.7)
            val snapStepOz = when {
                parameters.liquidChlorineUnit.equals("gal", ignoreCase = true) ->
                    (parameters.chlorineStepGal * 128.0).coerceAtLeast(16.0)
                parameters.liquidChlorineUnit.equals("qt", ignoreCase = true) -> 16.0
                else -> parameters.chlorineStepOz.coerceAtLeast(8.0)
            }
            recChlorineOz = roundToStep(ozNeeded, snapStepOz)
            val formatted = parameters.formatLiquidChlorine(ozNeeded)
            val detail = if (!parameters.liquidChlorineUnit.equals("oz", ignoreCase = true)) {
                " (${ozNeeded.toInt()} oz)"
            } else ""
            "Add $formatted$detail of 10% Liquid Chlorine to reach ${targetChlorine} ppm"
        } else if (freeChlorine > targetChlorine + 1.8) {
            "Chlorine elevated (${freeChlorine} ppm). Hold off chlorine additions."
        } else {
            "Chlorine is optimal at ${freeChlorine} ppm (target ${targetChlorine} ppm)."
        }

        // 2. Muriatic Acid dosage (31.45% 20° Baume)
        // Rule of thumb: to drop pH by 0.2 in 10,000 gal requires ~10-12 fl oz acid
        var recAcidOz = 0.0
        val phAdvice = if (pH > targetPh + 0.15) {
            val dropNeeded = pH - targetPh
            val ozAcid = (dropNeeded * 5.0 * (gallons / 10000.0) * 12.0)
            val snapStepOz = when {
                parameters.muriaticAcidUnit.equals("gal", ignoreCase = true) ->
                    (parameters.acidStepGal * 128.0).coerceAtLeast(16.0)
                parameters.muriaticAcidUnit.equals("qt", ignoreCase = true) -> 16.0
                else -> parameters.acidStepOz.coerceAtLeast(8.0)
            }
            recAcidOz = roundToStep(ozAcid, snapStepOz)
            val formatted = parameters.formatMuriaticAcid(ozAcid)
            val detail = if (!parameters.muriaticAcidUnit.equals("oz", ignoreCase = true)) {
                " (${ozAcid.toInt()} oz)"
            } else ""
            "Add $formatted$detail of 31.45% Muriatic Acid (around deep end perimeter) to reduce to $targetPh pH"
        } else if (pH < targetPh - 0.2) {
            val riseNeeded = targetPh - pH
            val ozSodaAsh = (riseNeeded * 5.0 * (gallons / 10000.0) * 6.0).toInt()
            "Add $ozSodaAsh oz Soda Ash (Sodium Carbonate) to raise pH to $targetPh"
        } else {
            "pH is balanced at $pH (target ${targetPh})"
        }

        // 3. Total Alkalinity (Sodium Bicarbonate / Baking soda)
        // 1.5 lbs of Baking Soda raises 10,000 gal by 10 ppm
        var recBicarbLbs = 0.0
        val alkAdvice = if (alkalinity < targetAlk - 15) {
            val rise = targetAlk - alkalinity
            val lbsBicarb = (rise / 10.0) * 1.5 * (gallons / 10000.0)
            recBicarbLbs = roundToStep(lbsBicarb, parameters.bakingSodaStepLbs.coerceAtLeast(0.5))
            val formatted = parameters.formatBakingSoda(lbsBicarb)
            "Add $formatted Sodium Bicarbonate to raise Alkalinity to $targetAlk ppm"
        } else if (alkalinity > targetAlk + 25) {
            "Alkalinity slightly high at ${alkalinity} ppm. Acid additions will gradually buffer this down."
        } else {
            "Total Alkalinity is balanced at ${alkalinity} ppm (target $targetAlk)"
        }

        // 4. Salt (if saltwater)
        // 30 lbs of pool salt raises 10,000 gal by ~360 ppm
        var recSaltLbs = 0.0
        val saltAdvice = if (isSaltwater) {
            if (saltPpm < targetSalt - 300) {
                val delta = targetSalt - saltPpm
                val lbsSalt = (delta / 360.0) * 30.0 * (gallons / 10000.0)
                val saltStep = if (parameters.saltUnit.equals("bags", ignoreCase = true)) {
                    (parameters.saltStepBags * parameters.saltBagWeightLbs).coerceAtLeast(20.0)
                } else {
                    10.0
                }
                recSaltLbs = roundToStep(lbsSalt, saltStep)
                val formatted = parameters.formatSalt(lbsSalt)
                "Add $formatted of pool salt around shallow shelf to reach $targetSalt ppm"
            } else if (saltPpm > targetSalt + 500) {
                "Salt high at ${saltPpm} ppm. Check sensor calibration before adding fresh water."
            } else {
                "Salt generator operating normally at ${saltPpm} ppm (target $targetSalt)"
            }
        } else {
            "Standard Chlorine Pool (Salt check not required)"
        }

        val isBalanced = (getChlorineStatus(freeChlorine, targetChlorine) == ChemLevelStatus.BALANCED) &&
                (getPhStatus(pH, targetPh) == ChemLevelStatus.BALANCED) &&
                (getAlkalinityStatus(alkalinity, targetAlk) == ChemLevelStatus.BALANCED)

        val summary = if (isBalanced) {
            "Water is balanced and swimmer-ready."
        } else {
            "Water requires chemical balancing adjustments."
        }

        return ChemicalDosagePlan(
            summary = summary,
            chlorineAdvice = chlorineAdvice,
            acidAdvice = phAdvice,
            alkalinityAdvice = alkAdvice,
            saltAdvice = saltAdvice,
            isWaterBalanced = isBalanced,
            recommendedChlorineOz = recChlorineOz,
            recommendedAcidOz = recAcidOz,
            recommendedBicarbLbs = recBicarbLbs,
            recommendedSaltLbs = recSaltLbs
        )
    }
}
