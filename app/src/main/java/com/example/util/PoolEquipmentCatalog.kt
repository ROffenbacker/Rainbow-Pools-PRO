package com.example.util

/**
 * Curated catalog of current residential and commercial pool equipment models
 * (Pentair, Hayward, Jandy/Fluidra, Sta-Rite, Waterway, Raypak, AquaCal,
 * Maytronics Dolphin, Polaris, CircuPool, AutoPilot, Beatbot, Aiper, Intermatic)
 * plus structured composer/parser helpers for Customer.equipmentNotes.
 */
object PoolEquipmentCatalog {

    const val NONE_LABEL = "None / Not Specified"

    val pumps: List<String> = listOf(
        NONE_LABEL,
        // Pentair
        "Pentair IntelliFlo3 VSF (3.0 HP)",
        "Pentair IntelliFlo3 VSF (1.5 HP)",
        "Pentair IntelliFlo VSF",
        "Pentair IntelliFloXF VSF",
        "Pentair SuperFlo VST",
        "Pentair WhisperFlo VST",
        "Pentair WhisperFloXF VS",
        // Hayward
        "Hayward TriStar VS 950 (2.7 HP)",
        "Hayward TriStar VS 900 (1.85 HP)",
        "Hayward Super Pump VS 700 (1.65 HP)",
        "Hayward Super Pump VS (2.26 HP)",
        "Hayward MaxFlo VS 500",
        "Hayward XE Series Ultra-High Efficiency",
        "Hayward Super Pump (Single Speed)",
        // Jandy / Zodiac
        "Jandy VS FloPro (2.7 HP VSF)",
        "Jandy VS FloPro (1.85 HP)",
        "Jandy VS PlusHP (2.7 HP)",
        "Jandy ePump VS (VSSHP)",
        "Jandy Stealth VS",
        // Sta-Rite
        "Sta-Rite IntelliPro3 VSF",
        "Sta-Rite SuperMax VS",
        "Sta-Rite Max-E-Pro XF VS",
        // Waterway & Commercial
        "Waterway Power Defender 270 VS",
        "Waterway Power Defender 165 VS",
        "Waterway Champion / Supreme Pump",
        "Pentair EQ Series Commercial",
        "Hayward HCP Commercial Pump",
        "Dual Variable-Speed Pumps"
    )

    val filters: List<String> = listOf(
        NONE_LABEL,
        // Pentair
        "Pentair Clean & Clear Plus 320 (Cartridge)",
        "Pentair Clean & Clear Plus 420 (Cartridge)",
        "Pentair Clean & Clear Plus 520 (Cartridge)",
        "Pentair Clean & Clear 150/200 (Single Cartridge)",
        "Pentair FNS Plus D.E. (48/60 sq ft)",
        "Pentair Quad D.E. (60/80/100 sq ft)",
        "Pentair Sand Dollar / Tagelus (Sand)",
        "Pentair Triton II Fiberglass (Sand)",
        // Hayward
        "Hayward SwimClear Quad Cartridge (325/425/525)",
        "Hayward StarClear Plus Single Cartridge (C1200/C1750)",
        "Hayward ProGrid D.E. (DE3620/DE4820/DE6020)",
        "Hayward ProSeries Sand Filter (S244T/S310T)",
        // Jandy
        "Jandy CV Series Cartridge (CV340/CV460/CV580)",
        "Jandy CL Series Cartridge (CL340/CL460)",
        "Jandy CS Single Cartridge (CS150/CS200)",
        "Jandy DEV Series D.E. (DEV48/DEV60)",
        "Jandy JS Series Sand Filter",
        // Sta-Rite & Waterway
        "Sta-Rite System:3 Modular Media (S7M120/S8M150)",
        "Sta-Rite Posi-Clear PXC Cartridge",
        "Waterway Crystal Water Cartridge (325/425/525)",
        "Waterway Crystal Water D.E."
    )

    val heaters: List<String> = listOf(
        NONE_LABEL,
        // Pentair
        "Pentair MasterTemp 400 (Gas)",
        "Pentair MasterTemp 250 (Gas)",
        "Pentair MasterTemp 200/300 (Gas)",
        "Pentair UltraTemp Heat Pump (110/140k BTU)",
        "Pentair ETi 400 High-Efficiency Gas",
        "Pentair UltraTemp ETi Hybrid",
        // Hayward
        "Hayward Universal H-Series H400FD (Gas)",
        "Hayward Universal H-Series H250FD (Gas)",
        "Hayward Universal HC Series HDF400 (Gas)",
        "Hayward HeatPro Heat Pump (HP21104T/HP21404T)",
        // Jandy
        "Jandy JXi 400 (Gas)",
        "Jandy JXi 260 (Gas)",
        "Jandy JXiQ Gas Heater",
        "Jandy JE Series Heat Pump (JE2500T/JE3000T)",
        "Jandy VersaTemp Heat/Chill Pump",
        // Raypak / Rheem
        "Raypak AVIA 404 (Gas)",
        "Raypak AVIA 264 (Gas)",
        "Raypak Digital 406A (Gas)",
        "Raypak Digital 266A (Gas)",
        "Raypak Crosswind V Heat Pump",
        // AquaCal & Other
        "AquaCal TropiCal T135 Heat Pump",
        "AquaCal HeatWave SuperQuiet SQ166R",
        "AquaCal HeatWave SuperQuiet SQ225 (Heat/Cool)",
        "Solar Thermal Pool Heating Panels",
        "Glacier Pool Chiller / Cooler"
    )

    val sanitizers: List<String> = listOf(
        NONE_LABEL,
        // Pentair
        "Pentair IntelliChlor IC40 (Salt)",
        "Pentair IntelliChlor IC60 (Salt)",
        "Pentair IntelliChlor IC20 (Salt)",
        "Pentair IntelliChlor Plus Series (Salt)",
        "Pentair iChlor 30 (Salt)",
        "Pentair Rainbow 320 Inline Feeder",
        "Pentair IntelliChem ORP/pH Controller",
        // Hayward
        "Hayward AquaRite S3 Omni (Salt)",
        "Hayward AquaRite 900 / T-Cell-15 (Salt)",
        "Hayward AquaRite T-Cell-9 (Salt)",
        "Hayward CL200 / CL220 Chlorinator",
        "Hayward Sense & Dispense ORP/pH",
        // Jandy
        "Jandy AquaPure PLC1400 (Salt)",
        "Jandy TruClear Salt System",
        "Jandy Nature2 Fusion Soft (Mineral + Salt)",
        // Other Salt, UV, Ozone, Feeders
        "CircuPool RJ-45 Plus / RJ-60 Plus (Salt)",
        "CircuPool Edge-40 (Salt)",
        "AutoPilot Pool Pilot Digital (RC-42/RC-52)",
        "Clear Comfort AOP / Ozone System",
        "Paramount UV2 / SpectraLight UV",
        "Stenner Peristaltic Liquid Feeder",
        "Manual Liquid Chlorine / Tablet Floater"
    )

    val automations: List<String> = listOf(
        NONE_LABEL,
        // Pentair
        "Pentair IntelliCenter (i5P/i8P/i10P)",
        "Pentair IntelliConnect",
        "Pentair EasyTouch (4/8)",
        "Pentair IntelliTouch + ScreenLogic2",
        // Hayward
        "Hayward OmniLogic",
        "Hayward OmniPL",
        "Hayward OmniHub Smart Control",
        "Hayward ProLogic / AquaPlus",
        // Jandy
        "Jandy AquaLink RS / iAquaLink 3.0",
        "Jandy AquaLink PDA",
        "Jandy AquaLink Z4",
        // Timers
        "Intermatic T104 Mechanical Time Clock",
        "Intermatic PE153 Digital Timer",
        "Manual Switch / Standalone VS Schedule"
    )

    val cleaners: List<String> = listOf(
        NONE_LABEL,
        // Robotic Plug-In
        "Dolphin Nautilus CC Plus (Robotic)",
        "Dolphin Premier (Robotic)",
        "Dolphin Sigma (Robotic)",
        "Dolphin Quantum (Robotic)",
        "Polaris VRX iQ+ (Robotic)",
        "Hayward TigerShark QC (Robotic)",
        "Pentair Prowler 920 / 930W (Robotic)",
        // Robotic Cordless
        "Beatbot AquaSense Pro / 2 (Cordless)",
        "Aiper Scuba S1 / S1 Pro (Cordless)",
        "Polaris Freedom (Cordless)",
        "Dolphin Liberty 300 / 400 (Cordless)",
        // Pressure-Side
        "Polaris 280 (Pressure + Booster)",
        "Polaris 380 / 3900 Sport (Pressure)",
        "Polaris 360 (Pressure - No Booster)",
        "Polaris Quattro Sport (Pressure)",
        "Pentair Racer / Legend (Pressure)",
        // Suction-Side & In-Floor
        "Hayward The PoolCleaner 2X/4X (Suction)",
        "Hayward Navigator Pro (Suction)",
        "Zodiac MX6 / MX8 Elite (Suction)",
        "Pentair Rebel / Kreepy Krauly (Suction)",
        "In-Floor System (Paramount PCC2000 / Caretaker)"
    )

    val boosterPumps: List<String> = listOf(
        NONE_LABEL,
        "Polaris PB4-60 Booster Pump",
        "Polaris PB4SQ High-Efficiency Booster",
        "Pentair Boost-Rite Booster Pump",
        "Hayward 6060 Booster Pump",
        "Jandy PB4-60 / Booster Pump"
    )

    val filterCleanIntervals: List<String> = listOf(
        NONE_LABEL,
        "Monthly",
        "Every 2 Months",
        "Quarterly (Every 3 Months)",
        "Semi-Annual (Every 6 Months)",
        "Backwash Weekly (Sand/DE)",
        "As Needed (PSI +8–10)"
    )

    data class EquipmentPreset(
        val id: String,
        val label: String,
        val config: ParsedEquipment
    )

    val presets: List<EquipmentPreset> = listOf(
        EquipmentPreset(
            id = "pentair_pro",
            label = "Pentair Pro Salt Pad",
            config = ParsedEquipment(
                pump = "Pentair IntelliFlo3 VSF (3.0 HP)",
                filter = "Pentair Clean & Clear Plus 420 (Cartridge)",
                heater = "Pentair MasterTemp 400 (Gas)",
                sanitizer = "Pentair IntelliChlor IC40 (Salt)",
                automation = "Pentair IntelliCenter (i5P/i8P/i10P)",
                cleaner = "Dolphin Nautilus CC Plus (Robotic)",
                filterCleanInterval = "Quarterly (Every 3 Months)"
            )
        ),
        EquipmentPreset(
            id = "hayward_omni",
            label = "Hayward Omni Salt Pad",
            config = ParsedEquipment(
                pump = "Hayward TriStar VS 950 (2.7 HP)",
                filter = "Hayward SwimClear Quad Cartridge (325/425/525)",
                heater = "Hayward Universal H-Series H400FD (Gas)",
                sanitizer = "Hayward AquaRite S3 Omni (Salt)",
                automation = "Hayward OmniLogic",
                cleaner = "Hayward TigerShark QC (Robotic)",
                filterCleanInterval = "Quarterly (Every 3 Months)"
            )
        ),
        EquipmentPreset(
            id = "jandy_iaqualink",
            label = "Jandy iAquaLink Pad",
            config = ParsedEquipment(
                pump = "Jandy VS FloPro (2.7 HP VSF)",
                filter = "Jandy CV Series Cartridge (CV340/CV460/CV580)",
                heater = "Jandy JXi 400 (Gas)",
                sanitizer = "Jandy TruClear Salt System",
                automation = "Jandy AquaLink RS / iAquaLink 3.0",
                cleaner = "Polaris 280 (Pressure + Booster)",
                boosterPump = "Polaris PB4-60 Booster Pump",
                filterCleanInterval = "Quarterly (Every 3 Months)"
            )
        ),
        EquipmentPreset(
            id = "standard_chlorine",
            label = "Standard Chlorine Pad",
            config = ParsedEquipment(
                pump = "Hayward Super Pump VS 700 (1.65 HP)",
                filter = "Hayward StarClear Plus Single Cartridge (C1200/C1750)",
                heater = NONE_LABEL,
                sanitizer = "Pentair Rainbow 320 Inline Feeder",
                automation = "Intermatic T104 Mechanical Time Clock",
                cleaner = "Hayward The PoolCleaner 2X/4X (Suction)",
                filterCleanInterval = "Monthly"
            )
        )
    )

    data class ParsedEquipment(
        val pump: String = NONE_LABEL,
        val filter: String = NONE_LABEL,
        val heater: String = NONE_LABEL,
        val sanitizer: String = NONE_LABEL,
        val automation: String = NONE_LABEL,
        val cleaner: String = NONE_LABEL,
        val boosterPump: String = NONE_LABEL,
        val filterPartNumber: String = "",
        val filterCleanInterval: String = NONE_LABEL,
        val installYear: String = "",
        val serialNumbers: String = "",
        val extraNotes: String = ""
    ) {
        val configuredCount: Int
            get() {
                var c = 0
                if (pump.isNotBlank() && pump != NONE_LABEL) c++
                if (filter.isNotBlank() && filter != NONE_LABEL) c++
                if (heater.isNotBlank() && heater != NONE_LABEL) c++
                if (sanitizer.isNotBlank() && sanitizer != NONE_LABEL) c++
                if (automation.isNotBlank() && automation != NONE_LABEL) c++
                if (cleaner.isNotBlank() && cleaner != NONE_LABEL) c++
                if (boosterPump.isNotBlank() && boosterPump != NONE_LABEL) c++
                return c
            }
    }

    /**
     * Parses an existing `equipmentNotes` string into structured selections while preserving
     * any legacy or custom notes inside `extraNotes`.
     */
    fun parseEquipmentNotes(raw: String): ParsedEquipment {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedEquipment()

        var pump = NONE_LABEL
        var filter = NONE_LABEL
        var heater = NONE_LABEL
        var sanitizer = NONE_LABEL
        var automation = NONE_LABEL
        var cleaner = NONE_LABEL
        var boosterPump = NONE_LABEL
        var filterPartNumber = ""
        var filterCleanInterval = NONE_LABEL
        var installYear = ""
        var serialNumbers = ""
        val leftover = mutableListOf<String>()

        val parts = trimmed.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            when {
                part.startsWith("Pump:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) pump = v
                }
                part.startsWith("Filter:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) filter = v
                }
                part.startsWith("Heater:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) heater = v
                }
                part.startsWith("Sanitizer:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) sanitizer = v
                }
                part.startsWith("Automation:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) automation = v
                }
                part.startsWith("Cleaner:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) cleaner = v
                }
                part.startsWith("Booster:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) boosterPump = v
                }
                part.startsWith("Part#:", ignoreCase = true) -> {
                    filterPartNumber = part.substringAfter(":").trim()
                }
                part.startsWith("Clean:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) filterCleanInterval = v
                }
                part.startsWith("Installed:", ignoreCase = true) -> {
                    installYear = part.substringAfter(":").trim()
                }
                part.startsWith("Serial:", ignoreCase = true) -> {
                    serialNumbers = part.substringAfter(":").trim()
                }
                part.startsWith("Notes:", ignoreCase = true) -> {
                    val v = part.substringAfter(":").trim()
                    if (v.isNotEmpty()) leftover.add(v)
                }
                else -> leftover.add(part)
            }
        }

        return ParsedEquipment(
            pump = pump,
            filter = filter,
            heater = heater,
            sanitizer = sanitizer,
            automation = automation,
            cleaner = cleaner,
            boosterPump = boosterPump,
            filterPartNumber = filterPartNumber,
            filterCleanInterval = filterCleanInterval,
            installYear = installYear,
            serialNumbers = serialNumbers,
            extraNotes = leftover.joinToString(" • ")
        )
    }

    /**
     * Composes structured equipment selections + part/service specs into the
     * concise, cross-platform `equipmentNotes` string stored in Room & Firestore.
     */
    fun formatEquipmentNotes(parsed: ParsedEquipment): String {
        val segments = mutableListOf<String>()
        if (parsed.pump.isNotBlank() && parsed.pump != NONE_LABEL) {
            segments.add("Pump: ${parsed.pump.trim()}")
        }
        if (parsed.filter.isNotBlank() && parsed.filter != NONE_LABEL) {
            segments.add("Filter: ${parsed.filter.trim()}")
        }
        if (parsed.heater.isNotBlank() && parsed.heater != NONE_LABEL) {
            segments.add("Heater: ${parsed.heater.trim()}")
        }
        if (parsed.sanitizer.isNotBlank() && parsed.sanitizer != NONE_LABEL) {
            segments.add("Sanitizer: ${parsed.sanitizer.trim()}")
        }
        if (parsed.automation.isNotBlank() && parsed.automation != NONE_LABEL) {
            segments.add("Automation: ${parsed.automation.trim()}")
        }
        if (parsed.cleaner.isNotBlank() && parsed.cleaner != NONE_LABEL) {
            segments.add("Cleaner: ${parsed.cleaner.trim()}")
        }
        if (parsed.boosterPump.isNotBlank() && parsed.boosterPump != NONE_LABEL) {
            segments.add("Booster: ${parsed.boosterPump.trim()}")
        }
        if (parsed.filterPartNumber.isNotBlank()) {
            segments.add("Part#: ${parsed.filterPartNumber.trim()}")
        }
        if (parsed.filterCleanInterval.isNotBlank() && parsed.filterCleanInterval != NONE_LABEL) {
            segments.add("Clean: ${parsed.filterCleanInterval.trim()}")
        }
        if (parsed.installYear.isNotBlank()) {
            segments.add("Installed: ${parsed.installYear.trim()}")
        }
        if (parsed.serialNumbers.isNotBlank()) {
            segments.add("Serial: ${parsed.serialNumbers.trim()}")
        }
        val extra = parsed.extraNotes.trim()
        if (extra.isNotEmpty()) {
            if (segments.isEmpty()) {
                segments.add(extra)
            } else {
                segments.add("Notes: $extra")
            }
        }
        return segments.joinToString(" | ").take(500)
    }
}
