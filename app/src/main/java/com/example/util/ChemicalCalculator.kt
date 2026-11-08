package com.example.util

data class ChemicalDosagePlan(
    val summary: String,
    val chlorineAdvice: String,
    val acidAdvice: String,
    val alkalinityAdvice: String,
    val saltAdvice: String,
    val isWaterBalanced: Boolean
)

enum class ChemLevelStatus {
    LOW,
    BALANCED,
    HIGH
}

object ChemicalCalculator {

    fun getChlorineStatus(freeChlorine: Double): ChemLevelStatus {
        return when {
            freeChlorine < 2.0 -> ChemLevelStatus.LOW
            freeChlorine > 4.5 -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getPhStatus(pH: Double): ChemLevelStatus {
        return when {
            pH < 7.2 -> ChemLevelStatus.LOW
            pH > 7.6 -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getAlkalinityStatus(alkalinity: Int): ChemLevelStatus {
        return when {
            alkalinity < 80 -> ChemLevelStatus.LOW
            alkalinity > 120 -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    fun getSaltStatus(saltPpm: Int): ChemLevelStatus {
        return when {
            saltPpm < 2700 -> ChemLevelStatus.LOW
            saltPpm > 3600 -> ChemLevelStatus.HIGH
            else -> ChemLevelStatus.BALANCED
        }
    }

    /**
     * Calculates recommended chemical additions based on pool gallons and current readings.
     */
    fun calculateDosage(
        gallons: Int,
        freeChlorine: Double,
        pH: Double,
        alkalinity: Int,
        saltPpm: Int,
        isSaltwater: Boolean
    ): ChemicalDosagePlan {
        val targetChlorine = 3.0
        val targetPh = 7.4
        val targetAlk = 100
        val targetSalt = 3200

        // 1. Chlorine dosage (10-12% Liquid Sodium Hypochlorite)
        // Rule of thumb: ~10.7 fl oz of 10% bleach raises 10,000 gal by 1 ppm
        val chlorineDelta = targetChlorine - freeChlorine
        val chlorineAdvice = if (chlorineDelta > 0.3) {
            val ozNeeded = (chlorineDelta * (gallons / 10000.0) * 10.7).toInt()
            "Add $ozNeeded fl oz of 10% Liquid Chlorine to reach ${targetChlorine} ppm"
        } else if (freeChlorine > 5.0) {
            "Chlorine elevated (${freeChlorine} ppm). Hold off chlorine additions."
        } else {
            "Chlorine is optimal at ${freeChlorine} ppm."
        }

        // 2. Muriatic Acid dosage (31.45% 20° Baume)
        // Rule of thumb: to drop pH by 0.2 in 10,000 gal requires ~10-12 fl oz acid
        val phAdvice = if (pH > 7.6) {
            val dropNeeded = pH - targetPh
            val ozAcid = (dropNeeded * 5.0 * (gallons / 10000.0) * 12.0).toInt()
            "Add $ozAcid fl oz of 31.45% Muriatic Acid (around deep end perimeter) to reduce to 7.4 pH"
        } else if (pH < 7.2) {
            val riseNeeded = targetPh - pH
            val ozSodaAsh = (riseNeeded * 5.0 * (gallons / 10000.0) * 6.0).toInt()
            "Add $ozSodaAsh oz Soda Ash (Sodium Carbonate) to raise pH to 7.4"
        } else {
            "pH is balanced at $pH (target 7.2 - 7.6)"
        }

        // 3. Total Alkalinity (Sodium Bicarbonate / Baking soda)
        // 1.5 lbs of Baking Soda raises 10,000 gal by 10 ppm
        val alkAdvice = if (alkalinity < 80) {
            val rise = targetAlk - alkalinity
            val lbsBicarb = String.format("%.1f", (rise / 10.0) * 1.5 * (gallons / 10000.0))
            "Add $lbsBicarb lbs Sodium Bicarbonate to raise Alkalinity to 100 ppm"
        } else if (alkalinity > 130) {
            "Alkalinity slightly high at ${alkalinity} ppm. Acid additions will gradually buffer this down."
        } else {
            "Total Alkalinity is balanced at ${alkalinity} ppm"
        }

        // 4. Salt (if saltwater)
        // 30 lbs of pool salt raises 10,000 gal by ~360 ppm
        val saltAdvice = if (isSaltwater) {
            if (saltPpm < 2800) {
                val delta = targetSalt - saltPpm
                val bagsNeeded = ((delta / 360.0) * 30.0 * (gallons / 10000.0) / 40.0).toInt() + 1
                "Add $bagsNeeded x 40lb bags of pool salt around shallow shelf"
            } else if (saltPpm > 3600) {
                "Salt high at ${saltPpm} ppm. Check sensor calibration before adding water."
            } else {
                "Salt generator operating normally at ${saltPpm} ppm"
            }
        } else {
            "Standard Chlorine Pool (Salt check not required)"
        }

        val isBalanced = (getChlorineStatus(freeChlorine) == ChemLevelStatus.BALANCED) &&
                (getPhStatus(pH) == ChemLevelStatus.BALANCED) &&
                (getAlkalinityStatus(alkalinity) == ChemLevelStatus.BALANCED)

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
            isWaterBalanced = isBalanced
        )
    }
}
