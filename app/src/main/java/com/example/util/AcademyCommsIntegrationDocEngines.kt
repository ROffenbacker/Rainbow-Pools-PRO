package com.example.util

import com.example.data.model.ChemicalSafetyProcedure
import com.example.data.model.CommChannel
import com.example.data.model.Customer
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.DigitalDocumentCategory
import com.example.data.model.DigitalDocumentRecord
import com.example.data.model.EmailConfig
import com.example.data.model.EquipmentErrorCodeRef
import com.example.data.model.EquipmentTroubleshootingGuide
import com.example.data.model.IntegrationCategory
import com.example.data.model.IntegrationConnector
import com.example.data.model.IntegrationStatus
import com.example.data.model.StripeConfig
import com.example.data.model.StudyFlashcard
import com.example.data.model.TechCareerTier
import com.example.data.model.TechnicianTrainingProgress
import com.example.data.model.TrainingModuleDefinition
import com.example.data.model.TrainingQuizQuestion
import com.example.data.model.TrainingVideoResource
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10

// =============================================================================
// 3. RAINBOW POOLS TRAINING ACADEMY ENGINE
// =============================================================================

data class QuizGradingResult(
    val correctCount: Int,
    val totalQuestions: Int,
    val scorePercent: Int,
    val passed: Boolean,
    val certificateCode: String
)

object TrainingAcademyEngine {
    const val CURRICULUM_VERSION = "v2.0"
    const val PASS_THRESHOLD_PERCENT = 80
    const val ADVANCED_PASS_THRESHOLD_PERCENT = 85

    val MODULES: List<TrainingModuleDefinition> = listOf(
        TrainingModuleDefinition(
            id = "mod_water_chem_lsi",
            title = "Water Chemistry & Langelier Saturation Index (LSI)",
            category = "Water Chemistry",
            durationMinutes = 25,
            difficulty = "Core Tech",
            track = "Core Foundation",
            passThresholdPercent = 80,
            xpPoints = 100,
            videoUrl = "https://www.youtube.com/@OrendaTechnologies",
            videoTitle = "Rule Your Pool: LSI, pH, Alkalinity & Calcium Series",
            videoChannel = "Orenda Technologies",
            summary = "Master chlorine effectiveness vs. CYA, pH ceiling, carbonate alkalinity, and keeping Florida plaster pools balanced between -0.30 and +0.30 LSI.",
            keyLessons = listOf(
                "Always measure Cyanuric Acid before dosing chlorine: target Free Chlorine at minimum 7.5% of CYA in residential pools.",
                "Maintain pH between 7.2 and 7.6 for optimal hypochlorous acid potency and swimmer comfort.",
                "Adjust Total Alkalinity (80–120 ppm) before fine-tuning pH to avoid pH bounce.",
                "Watch Calcium Hardness (250–350 ppm) and water temperature in Florida summers — high heat pushes LSI scale-forming quickly."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_lsi_1",
                    prompt = "What is the target balanced Langelier Saturation Index (LSI) range for plaster pools?",
                    options = listOf("-1.0 to +1.0", "-0.30 to +0.30", "+0.50 to +1.20", "-0.80 to -0.40"),
                    correctIndex = 1,
                    explanation = "Keeping LSI between -0.30 and +0.30 prevents aggressive plaster etching and calcium scale formation."
                ),
                TrainingQuizQuestion(
                    id = "q_lsi_2",
                    prompt = "If Cyanuric Acid (CYA) rises to 80 ppm, what happens to chlorine effectiveness?",
                    options = listOf("Chlorine becomes stronger", "Free chlorine needs to be higher to sanitize effectively", "pH drops automatically", "Salt cells stop drawing amps"),
                    correctIndex = 1,
                    explanation = "Higher CYA binds more free chlorine; Florida commercial pools cap CYA at 40 ppm under FAC 64E-9."
                ),
                TrainingQuizQuestion(
                    id = "q_lsi_3",
                    prompt = "When lowering pH with muriatic acid, what is the safest dilution practice?",
                    options = listOf("Pour water into concentrated acid", "Add acid directly into the skimmer", "Add acid to water / pour slowly over a deep return jet away from equipment", "Mix acid with liquid chlorine first"),
                    correctIndex = 2,
                    explanation = "Never mix acid and chlorine, and never add acid to the skimmer where it corrodes pump seals and heater cores."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_vsp_hydraulics",
            title = "Variable-Speed Pumps, Hydraulics & Seal Repair",
            category = "Equipment & Hydraulics",
            durationMinutes = 30,
            difficulty = "Intermediate",
            track = "Core Foundation",
            passThresholdPercent = 80,
            xpPoints = 100,
            videoUrl = "https://www.youtube.com/watch?v=Ayk3co2KetE",
            videoTitle = "Pool Pumps 101: How They Work & Troubleshooting Tips",
            videoChannel = "Swim University",
            summary = "Diagnose suction air leaks, cavitation, mechanical shaft seal failures, and optimize VSP RPM schedules for turnover and energy savings.",
            keyLessons = listOf(
                "Air bubbles in the pump strainer basket usually indicate a suction-side leak (lid O-ring, drain plug, union O-ring, or 3-way valve stem).",
                "Pump Affinity Law: cutting RPM in half reduces power consumption by ~87.5% while maintaining gentle filtration.",
                "Always replace the mechanical shaft seal and diffuser/seal-plate O-rings whenever swapping a motor.",
                "Check filter clean-start PSI and clean cartridges/DE grids whenever pressure rises 8–10 PSI above clean baseline."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_vsp_1",
                    prompt = "Persistent air bubbles inside the pump pot while running most commonly indicate:",
                    options = listOf("A return-side pressure leak", "A suction-side air leak", "Low cyanuric acid", "High calcium hardness"),
                    correctIndex = 1,
                    explanation = "Vacuum pressure on the suction side pulls outside air through worn lid O-rings, unions, or valve stems."
                ),
                TrainingQuizQuestion(
                    id = "q_vsp_2",
                    prompt = "When should a cartridge or DE filter typically be cleaned or backwashed?",
                    options = listOf("Only once a year", "When gauge pressure rises 8–10 PSI over clean starting pressure", "When PSI drops to zero", "Every single day"),
                    correctIndex = 1,
                    explanation = "An 8–10 PSI rise over clean baseline indicates loaded media restricting flow and turnover."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_fl_64e9_commercial",
            title = "Florida FAC 64E-9 Commercial Pool Compliance",
            category = "Compliance & Safety",
            durationMinutes = 25,
            difficulty = "Certification Prep",
            track = "Core Foundation",
            passThresholdPercent = 80,
            xpPoints = 100,
            videoUrl = "https://www.youtube.com/watch?v=7P3EtQOUDHU",
            videoTitle = "How To Clean Your Pool Filter (Cartridge, Sand, D.E.)",
            videoChannel = "Swim University",
            summary = "Essential Florida Department of Health rules for HOA, hotel, and apartment pools including sanitizer minimums, VGB drain safety, and closure triggers.",
            keyLessons = listOf(
                "Pool Free Chlorine must stay 1.0–10.0 ppm (Spas: 2.0–10.0 ppm); pH must remain 7.2–7.8.",
                "Main drain grates must be clearly visible from the pool deck at all times — cloudy water requires immediate closure.",
                "VGB anti-entrapment drain covers have stamped expiration lives (commonly 5–7 years) and must be intact and secure.",
                "Self-closing, self-latching perimeter gates, depth markers, shepherd's hook, and life ring must be verified on every commercial visit."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_64e9_1",
                    prompt = "Under Florida FAC 64E-9, what is the required minimum Free Chlorine for a commercial spa?",
                    options = listOf("0.5 ppm", "1.0 ppm", "2.0 ppm", "5.0 ppm"),
                    correctIndex = 2,
                    explanation = "Commercial spas require higher sanitizer (2.0–10.0 ppm FC) due to elevated temperature and bather-to-water ratio."
                ),
                TrainingQuizQuestion(
                    id = "q_64e9_2",
                    prompt = "Which condition requires IMMEDIATE closure of a commercial pool?",
                    options = listOf("Minor leaves on deck", "Main drain is not clearly visible from deck", "Water temp is 82°F", "Filter pressure is 14 PSI"),
                    correctIndex = 1,
                    explanation = "Lack of main drain visibility is an immediate drowning/life-safety closure violation."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_chem_safety_osha",
            title = "Chemical Safety, Truck Storage & HAZCOM",
            category = "Safety & OSHA",
            durationMinutes = 20,
            difficulty = "Mandatory",
            track = "Core Foundation",
            passThresholdPercent = 80,
            xpPoints = 100,
            videoUrl = "https://www.youtube.com/watch?v=9JVApTiCQIg",
            videoTitle = "How to Safely Prime & Service Pool Equipment",
            videoChannel = "Swim University",
            summary = "Prevent exothermic chlorine-acid gas releases, properly segregate truck chemicals, and execute emergency spill and eye-wash protocols.",
            keyLessons = listOf(
                "NEVER mix liquid chlorine (sodium hypochlorite) or cal-hypo with muriatic acid — it creates lethal chlorine gas immediately.",
                "Segregate oxidizers (chlorine/shock) from acids and organic materials inside ventilated, strapped truck bins.",
                "Always wear splash goggles and chemical-resistant gloves when pouring muriatic acid or handling dry cal-hypo.",
                "Keep SDS binder (digital & printed), potable eyewash bottles, and baking soda neutralizer accessible on every service truck."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_osha_1",
                    prompt = "What dangerous hazard occurs if muriatic acid contacts liquid chlorine?",
                    options = listOf("Water turns purple", "Immediate release of toxic chlorine gas", "Salt dissolves faster", "No reaction occurs"),
                    correctIndex = 1,
                    explanation = "Acid reacting with hypochlorite instantaneously liberates hazardous chlorine gas — keep separate at all times."
                ),
                TrainingQuizQuestion(
                    id = "q_osha_2",
                    prompt = "What is the minimum PPE when pouring concentrated muriatic acid?",
                    options = listOf("Sunglasses only", "Chemical splash goggles and chemical-resistant gloves", "No PPE needed outdoors", "Cotton work gloves"),
                    correctIndex = 1,
                    explanation = "Splash goggles and chemical-resistant nitrile/neoprene gloves protect eyes and skin from acid burns."
                )
            )
        ),
        // ---- ADVANCED SPECIALIST & EXAM PREP TRACK (85% PASS, 200 XP) ----
        TrainingModuleDefinition(
            id = "mod_adv_lsi_metals",
            title = "Advanced Exam: LSI, Scaling & Metal Staining",
            category = "Water Chemistry",
            durationMinutes = 40,
            difficulty = "Advanced Exam",
            track = "Advanced Specialist",
            passThresholdPercent = 85,
            xpPoints = 200,
            videoUrl = "https://www.youtube.com/@OrendaTechnologies",
            videoTitle = "Orenda Rule Your Pool: Deep-Dive LSI & Carbonate Alkalinity",
            videoChannel = "Orenda Technologies",
            summary = "Master-level diagnostics for cold-water etching, Henry's Law CO2 outgassing, carbonate alkalinity correction (CYA adjustment), copper vs. iron stains, and calcium nodule remediation.",
            keyLessons = listOf(
                "Carbonate Alkalinity = Total Alkalinity − (CYA × 0.33). High CYA masks true buffering capacity in LSI math.",
                "Water temperature drops of 20°F lower the LSI by roughly −0.20, turning mildly balanced summer water corrosive in winter.",
                "Aerate + lower TA carefully to stop constant pH bounce from Henry's Law CO2 outgassing (spillovers, bubblers, salt cells).",
                "Test stains before acid washing: Vitamin C (ascorbic acid) lifts iron stains; sulfamic acid / chelation handles copper blue-green stains."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_alsi_1",
                    prompt = "A pool reads TA 90 ppm and CYA 90 ppm at pH 7.4. What is the approximate Carbonate Alkalinity used in the LSI calculation?",
                    options = listOf("90 ppm", "60 ppm", "30 ppm", "120 ppm"),
                    correctIndex = 1,
                    explanation = "Carbonate Alkalinity subtracts roughly 1/3 of CYA: 90 − (90 × 0.33) ≈ 60 ppm."
                ),
                TrainingQuizQuestion(
                    id = "q_alsi_2",
                    prompt = "Why does a pool with a raised spillover spa and salt generator constantly drift up in pH?",
                    options = listOf("Excess calcium hardness", "Henry's Law CO2 outgassing caused by aeration & turbulence", "Low TDS", "High phosphates"),
                    correctIndex = 1,
                    explanation = "Turbulence strips dissolved CO2 into the air, forcing pH upward toward equilibrium. Lowering TA (60–80 ppm) slows the drift."
                ),
                TrainingQuizQuestion(
                    id = "q_alsi_3",
                    prompt = "When water temperature drops from 85°F to 55°F with no chemical changes, what happens to the LSI?",
                    options = listOf("It rises significantly (more scaling)", "It drops (becomes more aggressive/corrosive)", "It stays identical", "CYA doubles"),
                    correctIndex = 1,
                    explanation = "Colder water holds more dissolved calcium, dropping the temperature factor and pushing LSI negative (aggressive/etching)."
                ),
                TrainingQuizQuestion(
                    id = "q_alsi_4",
                    prompt = "A brown stain on plaster disappears instantly when rubbed with a crushed Vitamin C tablet. What metal caused it?",
                    options = listOf("Copper", "Iron", "Magnesium", "Sodium"),
                    correctIndex = 1,
                    explanation = "Ascorbic acid (Vitamin C) specifically reduces and lifts iron staining. Always follow with a sequestrant and lower pH/FC briefly."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_adv_salt_automation",
            title = "Advanced Exam: Salt Cells, Flow & Automation",
            category = "Equipment & Hydraulics",
            durationMinutes = 35,
            difficulty = "Advanced Exam",
            track = "Advanced Specialist",
            passThresholdPercent = 85,
            xpPoints = 200,
            videoUrl = "https://www.youtube.com/@HaywardPoolProducts",
            videoTitle = "Hayward AquaRite & Automation Official Training",
            videoChannel = "Hayward Pool Products",
            summary = "Deep diagnostics for Hayward AquaRite & Pentair IntelliChlor salt cells, false low-salt readings, thermistor failures, flow switch RPM tuning, and ORP/pH automation.",
            keyLessons = listOf(
                "Never add salt based solely on the board readout — always verify with an independent drop test (Taylor K-1766) or calibrated TDS/salt meter.",
                "Over-cleaning titanium cell blades with harsh acid strips the ruthenium/iridium catalytic coating — ONLY acid-wash when visible white calcium scale bridges plates.",
                "A VSP set too low (e.g., 1,100 RPM) often fails to close the salt cell flow switch, triggering 'NO FLOW' even when water is circulating.",
                "When acid-washing a cell in a stand, use 4 parts water to 1 part muriatic acid (ALWAYS add acid to water, max 10–15 min soak)."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_asalt_1",
                    prompt = "A Hayward AquaRite displays 2,200 ppm ('Check Salt'), but your Taylor K-1766 drop test reads 3,400 ppm. What should you do FIRST?",
                    options = listOf("Dump 2 bags of salt immediately", "Inspect cell for scale, cold water cutoff, or failing cell/thermistor", "Acid wash the controller board", "Set super-chlorinate for 7 days"),
                    correctIndex = 1,
                    explanation = "Never trust a failing board readout over a verified chemical drop test; scale, cold water, or end-of-life blades distort amp-based salt readings."
                ),
                TrainingQuizQuestion(
                    id = "q_asalt_2",
                    prompt = "What is the proper acid-to-water ratio and mixing order when cleaning a heavily scaled salt cell?",
                    options = listOf("100% pure muriatic acid", "1 part water poured into 4 parts acid", "1 part muriatic acid poured slowly into 4 parts water", "Equal parts liquid chlorine and acid"),
                    correctIndex = 2,
                    explanation = "Always add acid to water (4:1 water-to-acid) to prevent violent exothermic splashing and protect titanium coatings."
                ),
                TrainingQuizQuestion(
                    id = "q_asalt_3",
                    prompt = "A customer installed a new VSP and now the salt cell shows 'NO FLOW' during the morning schedule. Most likely cause?",
                    options = listOf("Low CYA", "Pump RPM is too low to close the flow switch", "Too much salt", "High pH"),
                    correctIndex = 1,
                    explanation = "Flow switches require minimum GPM; raising VSP RPM by 200–400 RPM during chlorination windows keeps the switch closed."
                ),
                TrainingQuizQuestion(
                    id = "q_asalt_4",
                    prompt = "Below roughly what water temperature do most IntelliChlor and AquaRite cells enter cold-water cutoff?",
                    options = listOf("80°F", "72°F", "50–60°F", "32°F"),
                    correctIndex = 2,
                    explanation = "Cold water drastically drops conductivity and accelerates cell damage; cells pause generation around 50–60°F."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_adv_heaters_bonding",
            title = "Advanced Exam: Heaters, Bonding & Electrical Safety",
            category = "Compliance & Safety",
            durationMinutes = 35,
            difficulty = "Advanced Exam",
            track = "Advanced Specialist",
            passThresholdPercent = 85,
            xpPoints = 200,
            videoUrl = "https://www.youtube.com/@PentairPool",
            videoTitle = "Pentair Pool Heaters, Pumps & Equipment Tutorials",
            videoChannel = "Pentair Pool",
            summary = "Diagnose MasterTemp/Raypak heater fault codes (AFS, HLS, SFS, LO), check equipotential bonding grids (NEC 680), verify GFCI protection, and prevent heat exchanger corrosion.",
            keyLessons = listOf(
                "NEC Article 680 requires #8 solid bare copper equipotential bonding connecting all metallic pool pad equipment (pumps, heaters, ladders, rails, automation).",
                "Persistent low pH (<7.0) or dumping acid into skimmers turns copper heat exchangers green and causes pinhole leaks within months.",
                "Always check filter cleanliness and bypass valves FIRST when seeing heater 'LO' (low flow) or 'HLS' (high limit switch) faults.",
                "Lock out breakers and verify 0V with a calibrated multimeter before opening any junction box, motor rear bell, or heater control cabinet."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_aheat_1",
                    prompt = "Which wire size is required by NEC Article 680 for the bare solid copper equipotential bonding grid at a pool pad?",
                    options = listOf("#14 stranded", "#12 insulated THHN", "#8 solid bare copper", "#18 thermostat wire"),
                    correctIndex = 2,
                    explanation = "NEC 680.26 mandates #8 solid bare copper bonding wire connecting metallic equipment to eliminate voltage gradients."
                ),
                TrainingQuizQuestion(
                    id = "q_aheat_2",
                    prompt = "A gas heater fires for 15 seconds, bangs loudly, and shuts down with an 'HLS' (High Limit Switch) error. Most likely cause?",
                    options = listOf("High CYA", "Restricted water flow / failed thermal regulator / stuck bypass valve", "Low salt", "Dirty skimmer net only"),
                    correctIndex = 1,
                    explanation = "Poor internal water flow or a failed thermal regulator causes superheating inside the exchanger, tripping the High Limit Switch."
                ),
                TrainingQuizQuestion(
                    id = "q_aheat_3",
                    prompt = "Blue-green staining on white plaster right below return jets paired with copper heater erosion is caused by:",
                    options = listOf("High pH >8.2", "Prolonged low pH / acidic water or skimmer acid dosing corroding copper heat exchanger", "Too much baking soda", "Excess sun"),
                    correctIndex = 1,
                    explanation = "Low pH dissolves copper from heater cores into solution, which then precipitates as blue-green stains on pool plaster."
                ),
                TrainingQuizQuestion(
                    id = "q_aheat_4",
                    prompt = "Before touching wiring inside a pump motor capacitor compartment or heater panel, what is mandatory?",
                    options = listOf("Turn off the wall switch only", "Cut power at the breaker, lock out, and verify 0V with a multimeter", "Wear cotton gloves", "Set timer to OFF"),
                    correctIndex = 1,
                    explanation = "Timers and relay switches can fail closed or feed dual-leg 240V — always disconnect breaker power and verify zero voltage."
                )
            )
        ),
        TrainingModuleDefinition(
            id = "mod_adv_hydraulics_filter",
            title = "Advanced Exam: TDH, Turnover & Filter Engineering",
            category = "Equipment & Hydraulics",
            durationMinutes = 35,
            difficulty = "Advanced Exam",
            track = "Advanced Specialist",
            passThresholdPercent = 85,
            xpPoints = 200,
            videoUrl = "https://www.youtube.com/watch?v=S-qE9oe8pu4",
            videoTitle = "Pool Pump Not Priming? How to Fix It Fast",
            videoChannel = "Swim University",
            summary = "Calculate required commercial/residential turnover GPM, understand Total Dynamic Head (TDH) and pipe sizing velocity limits, and compare Sand vs. Cartridge vs. DE filtration.",
            keyLessons = listOf(
                "Turnover GPM = Pool Gallons ÷ (Turnover Hours × 60). Example: 24,000 gal ÷ (8 hr × 60) = 50 GPM.",
                "Never exceed ~6 ft/sec suction velocity or ~8 ft/sec return velocity (prevents cavitation, water hammer, and excessive TDH).",
                "Filtration fineness comparison: Sand (~20–40 microns), Cartridge (~10–15 microns), DE (~2–5 microns).",
                "When upgrading a pump on 1.5\" plumbing, verify maximum pipe GPM so you don't create cavitation or burst older filter tanks."
            ),
            quiz = listOf(
                TrainingQuizQuestion(
                    id = "q_ahyd_1",
                    prompt = "A 36,000-gallon commercial pool requires a 6-hour turnover. What minimum flow rate (GPM) is needed?",
                    options = listOf("60 GPM", "80 GPM", "100 GPM", "150 GPM"),
                    correctIndex = 2,
                    explanation = "36,000 ÷ (6 hours × 60 min) = 36,000 ÷ 360 = 100 GPM."
                ),
                TrainingQuizQuestion(
                    id = "q_ahyd_2",
                    prompt = "Which pool filter media traps the smallest particles (down to ~2–5 microns)?",
                    options = listOf("Silica Sand", "Standard Cartridge", "Diatomaceous Earth (DE)", "Glass Bead Sand"),
                    correctIndex = 2,
                    explanation = "DE powder coats internal grids to capture microscopic particles down to 2–5 microns — ideal for ultra-clear water."
                ),
                TrainingQuizQuestion(
                    id = "q_ahyd_3",
                    prompt = "Under the Pump Affinity Laws, cutting pump RPM in half (e.g., 3,450 → 1,725 RPM) reduces electrical wattage by roughly:",
                    options = listOf("25%", "50%", "75%", "87.5%"),
                    correctIndex = 3,
                    explanation = "Power varies with the cube of RPM: (0.5)³ = 0.125, saving approximately 87.5% electricity!"
                ),
                TrainingQuizQuestion(
                    id = "q_ahyd_4",
                    prompt = "What is the recommended maximum water velocity on the SUCTION side of PVC pool plumbing?",
                    options = listOf("6 ft/sec", "15 ft/sec", "25 ft/sec", "2 ft/sec"),
                    correctIndex = 0,
                    explanation = "Keeping suction velocity at or below 6 ft/sec reduces vacuum head, noise, entrapment hazard, and impeller cavitation."
                )
            )
        )
    )

    val TRAINING_VIDEOS: List<TrainingVideoResource> = listOf(
        TrainingVideoResource(
            id = "vid_filter_clean",
            title = "How To Clean Your Pool Filter (Cartridge, Sand & DE)",
            channel = "Swim University",
            topic = "Filters",
            durationLabel = "Full Guide",
            description = "Step-by-step walkthrough covering pressure relief, cartridge pleat rinsing, sand backwash/rinse cycles, and DE grid teardowns.",
            url = "https://www.youtube.com/watch?v=7P3EtQOUDHU"
        ),
        TrainingVideoResource(
            id = "vid_pump_101",
            title = "Pool Pumps 101: How They Work & Troubleshooting",
            channel = "Swim University",
            topic = "Pumps & Hydraulics",
            durationLabel = "Core Class",
            description = "Pump anatomy, suction-side valves, turnover rates, and fast diagnostics for noisy or weak-flow pads.",
            url = "https://www.youtube.com/watch?v=Ayk3co2KetE"
        ),
        TrainingVideoResource(
            id = "vid_prime_2min",
            title = "Pool Pump Not Priming? How to Fix It in 2 Minutes",
            channel = "Swim University",
            topic = "Pumps & Hydraulics",
            durationLabel = "Quick Fix",
            description = "Rapid field checklist for dry baskets, air leaks, skimmer water level, and lid O-ring sealing.",
            url = "https://www.youtube.com/watch?v=S-qE9oe8pu4"
        ),
        TrainingVideoResource(
            id = "vid_prime_detail",
            title = "How to Quickly Prime a Pool Pump Safely",
            channel = "Swim University",
            topic = "Safety & Startup",
            durationLabel = "Tutorial",
            description = "Multiport valve positioning, housing fill procedure, and protecting mechanical shaft seals from dry-run heat.",
            url = "https://www.youtube.com/watch?v=9JVApTiCQIg"
        ),
        TrainingVideoResource(
            id = "vid_prime_startup",
            title = "How to Prime a Swimming Pool Pump (Startup)",
            channel = "Swim University",
            topic = "Pumps & Hydraulics",
            durationLabel = "Startup",
            description = "Seasonal startup flow checklist to restore smooth prime and verify clean starting filter PSI.",
            url = "https://www.youtube.com/watch?v=Rok3I18bPPw"
        ),
        TrainingVideoResource(
            id = "vid_orenda_lsi",
            title = "Rule Your Pool: LSI, pH, Alkalinity & Calcium Series",
            channel = "Orenda Technologies",
            topic = "Water Chemistry",
            durationLabel = "Pro Series",
            description = "Official Orenda channel covering Henry's Law CO2 outgassing, carbonate alkalinity, and balanced LSI water chemistry.",
            url = "https://www.youtube.com/@OrendaTechnologies"
        ),
        TrainingVideoResource(
            id = "vid_hayward_pro",
            title = "AquaRite Salt Systems, VSP & Automation Training",
            channel = "Hayward Pool Products",
            topic = "Salt & Automation",
            durationLabel = "Official",
            description = "Manufacturer tutorials for Hayward TurboCell cleaning, flow switches, OmniLogic automation, and pumps.",
            url = "https://www.youtube.com/@HaywardPoolProducts"
        ),
        TrainingVideoResource(
            id = "vid_pentair_pro",
            title = "IntelliChlor, Filters, Heaters & VSP Field Guides",
            channel = "Pentair Pool",
            topic = "Salt & Automation",
            durationLabel = "Official",
            description = "Manufacturer troubleshooting and maintenance guides for Pentair IntelliFlo, IntelliChlor, Clean & Clear, and MasterTemp.",
            url = "https://www.youtube.com/@PentairPool"
        )
    )

    val EQUIPMENT_ERROR_CODES: List<EquipmentErrorCodeRef> = listOf(
        EquipmentErrorCodeRef("Pentair", "HLS", "MasterTemp / Max-E-Therm", "High Limit Switch tripped (>135°F)", "Clean filter, verify bypass valve & thermal regulator"),
        EquipmentErrorCodeRef("Pentair", "AFS", "MasterTemp / Max-E-Therm", "Air Flow Switch open (vent/blower)", "Check blower power, clear spider webs in sensing tubing"),
        EquipmentErrorCodeRef("Pentair", "SFS", "MasterTemp / Max-E-Therm", "Stack Flue Sensor (>480°F exhaust)", "Inspect scaled/sooted heat exchanger & gas pressure"),
        EquipmentErrorCodeRef("Pentair", "E01 / E05", "MasterTemp / Max-E-Therm", "Thermistor open or shorted", "Check wire harness & ohm out thermistor sensor"),
        EquipmentErrorCodeRef("Pentair", "NO FLOW", "IntelliChlor IC20/IC40", "Flow switch open / low GPM", "Raise VSP RPM, clean filter & clear debris from flow flapper"),
        EquipmentErrorCodeRef("Pentair", "LOW SALT", "IntelliChlor IC20/IC40", "Conductivity below ~2,800 ppm", "Verify with drop test first; inspect blades & temp"),
        EquipmentErrorCodeRef("Hayward", "LO", "H-Series Gas Heater", "Low water pressure / flow", "Clean filter, open valves, check water pressure switch"),
        EquipmentErrorCodeRef("Hayward", "IF", "H-Series Gas Heater", "Ignition Failure (3 failed tries)", "Check gas valve ON, igniter glow, flame sensor & ground"),
        EquipmentErrorCodeRef("Hayward", "HF", "H-Series Gas Heater", "Flame sensed with gas valve closed", "Turn off gas & power; inspect control board/gas valve"),
        EquipmentErrorCodeRef("Hayward", "CHECK SALT", "AquaRite TurboCell", "Avg salt reading below 2,700 ppm", "Drop-test water; recalibrate avg salt or inspect cell life"),
        EquipmentErrorCodeRef("Jandy", "LOW TEMP", "AquaPure / Nature2", "Water temperature below cutoff", "Normal in cool weather; verify temp sensor if warm"),
        EquipmentErrorCodeRef("Jandy", "170 / 172", "AquaPure Ei / PLC", "Flow / salinity sensor fault", "Check tri-sensor cord, clean cell plates, verify GPM")
    )

    val STUDY_FLASHCARDS: List<StudyFlashcard> = listOf(
        StudyFlashcard("fc_1", "Chemistry", "Target LSI range for plaster pools?", "−0.30 to +0.30 (0.00 ideal). Below −0.30 is aggressive/etching; above +0.30 is scale-forming."),
        StudyFlashcard("fc_2", "Chemistry", "Minimum Free Chlorine as % of CYA?", "7.5% of CYA (e.g., at 40 ppm CYA, maintain at least 3.0 ppm FC)."),
        StudyFlashcard("fc_3", "FL 64E-9", "Commercial Spa FC & pH rules (FL)?", "Free Chlorine: 2.0–10.0 ppm. pH: 7.2–7.8. Main drain MUST be clearly visible."),
        StudyFlashcard("fc_4", "FL 64E-9", "Maximum CYA in Florida commercial pools?", "40 ppm (never use stabilized trichlor exclusively in high-CYA commercial pools)."),
        StudyFlashcard("fc_5", "Hydraulics", "Formula for Turnover GPM?", "Pool Gallons ÷ (Turnover Hours × 60). Example: 24,000 ÷ 480 = 50 GPM."),
        StudyFlashcard("fc_6", "Hydraulics", "Pump Affinity Law: halve RPM = ?", "Power drops to (0.5)³ = 12.5% → ~87.5% energy savings!"),
        StudyFlashcard("fc_7", "Filters", "When to clean Cartridge or DE filter?", "When gauge pressure rises 8–10 PSI above clean starting pressure."),
        StudyFlashcard("fc_8", "Filters", "Micron ratings: Sand vs. Cartridge vs. DE?", "Sand: ~20–40µ • Cartridge: ~10–15µ • DE: ~2–5µ (finest)."),
        StudyFlashcard("fc_9", "Salt Systems", "Acid-wash mix ratio & order?", "1 part muriatic acid added INTO 4 parts water. NEVER water into acid!"),
        StudyFlashcard("fc_10", "Safety", "What happens if chlorine mixes with acid?", "Instant exothermic release of lethal chlorine gas. Always segregate & use separate cups."),
        StudyFlashcard("fc_11", "Electrical", "NEC 680 bonding wire requirement?", "#8 solid bare copper wire connecting pump, heater, rails & water bonding plate."),
        StudyFlashcard("fc_12", "Stains", "Vitamin C lifts stain = what metal?", "Iron! Blue-green stains that ignore Vitamin C are usually copper (check low pH / heater core).")
    )

    val TROUBLESHOOTING_GUIDES: List<EquipmentTroubleshootingGuide> = listOf(
        EquipmentTroubleshootingGuide(
            id = "ts_pump_no_prime",
            equipmentCategory = "Pump",
            symptomTitle = "Pump Loses Prime / Air Bubbles in Strainer Lid",
            urgency = "High",
            diagnosticSteps = listOf(
                "Verify pool water level is halfway up the skimmer throat and weir door is not stuck.",
                "Inspect pump lid O-ring for flat spots, cracks, or missing PTFE silicone lube.",
                "Pour slow stream of water over suction union, drain plugs, and 3-way Jandy valve stem while pump runs to watch for temporary bubble clearing.",
                "Check impeller throat for pine needles or hair clogs with power locked OFF."
            ),
            probableCauses = listOf(
                "Dry/worn pump lid O-ring or cracked clear lid",
                "Leaking suction union O-ring or loose drain plug",
                "Worn 3-way diverter valve stem O-rings",
                "Clogged impeller or failing mechanical shaft seal"
            ),
            fieldFixes = listOf(
                "Clean and lubricate lid O-ring with PTFE lube (never petroleum jelly); replace if stretched.",
                "Rebuild 3-way suction valve O-rings and re-tape threaded suction fittings.",
                "If water drips under seal plate, build a Shaft Seal / Pump Rebuild estimate."
            )
        ),
        EquipmentTroubleshootingGuide(
            id = "ts_salt_no_cl",
            equipmentCategory = "Salt System",
            symptomTitle = "Salt Cell Powered On But Zero Chlorine Production",
            urgency = "Medium",
            diagnosticSteps = listOf(
                "Confirm salinity with independent Taylor/digital test (target 3,000–3,400 ppm) vs board reading.",
                "Check water temperature (most cells shut down below 52°F–60°F) and flow switch LED.",
                "Inspect titanium cell plates for white calcium scale buildup.",
                "Test chlorine directly from a return jet while set to Super Chlorinate / 100%."
            ),
            probableCauses = listOf(
                "Calcium scaling insulating titanium plates",
                "Failed salinity/temp thermistor or worn cell plates (>5 yrs)",
                "Low pump RPM failing to trigger the flow switch",
                "Zero CYA letting Florida UV burn chlorine faster than cell output"
            ),
            fieldFixes = listOf(
                "Clean scaled cell with mild 4:1 water-to-acid rinse (only when scaled; avoid over-acidifying).",
                "Raise VSP filtration RPM by 200–300 RPM so flow switch stays closed reliably.",
                "Balance CYA to 60–70 ppm or quote replacement Salt Cell (T-Cell-15 / IC40)."
            )
        ),
        EquipmentTroubleshootingGuide(
            id = "ts_heater_low_flow",
            equipmentCategory = "Heater",
            symptomTitle = "Gas Heater Cycles Short / 'LO' / 'HLS' / 'AFS' Error",
            urgency = "High",
            diagnosticSteps = listOf(
                "Clean filter and verify strong return flow before blaming heater electronics.",
                "Inspect internal thermal regulator and bypass valve inside header manifold.",
                "Check gas supply pressure and vent blower air-flow switch tubing for spider webs/condensation.",
                "Confirm VSP speeds up automatically when heater calls for heat."
            ),
            probableCauses = listOf(
                "Dirty filter or low VSP speed tripping pressure switch ('LO')",
                "Corroded thermal regulator causing High Limit Switch ('HLS') trip",
                "Blocked air-flow switch tube or failing igniter ('AFS'/'IGN')"
            ),
            fieldFixes = listOf(
                "Perform filter clean and increase heater-mode RPM.",
                "Replace thermal regulator and test high-limit sensors.",
                "Quote Heat Exchanger / Heater Replacement via Smart Estimator if manifold is leaking."
            )
        ),
        EquipmentTroubleshootingGuide(
            id = "ts_green_pool",
            equipmentCategory = "Water Quality",
            symptomTitle = "Green / Algae-Bloom Pool Recovery Protocol",
            urgency = "High",
            diagnosticSteps = listOf(
                "Test pH, Alkalinity, CYA, and Phosphates before shocking.",
                "Lower pH to 7.2 so liquid chlorine operates at peak hypochlorous efficiency.",
                "Confirm filter cartridges/grids are intact and pump runs 24/7 during recovery.",
                "Check if CYA > 90 ppm (partial dilution may be required for effective SLAM)."
            ),
            probableCauses = listOf(
                "Extended chlorine depletion after heavy rain or high bather load",
                "CYA chlorine lock (>100 ppm)",
                "Failed pump timer / clogged filter preventing circulation"
            ),
            fieldFixes = listOf(
                "Brush walls/steps thoroughly, vacuum heavy organic sludge to waste if equipped.",
                "Dose shock chlorine to breakpoint (10–20 ppm depending on CYA), follow with filter clean after 24–48h.",
                "Retest phosphates after algae clears and treat if >500 ppb."
            )
        )
    )

    val CHEMICAL_SAFETY_PROCEDURES: List<ChemicalSafetyProcedure> = listOf(
        ChemicalSafetyProcedure(
            id = "safe_muriatic_acid",
            title = "Muriatic Acid (31.45% HCl) Handling & Pouring",
            hazardClass = "Corrosive — Severe Eye & Respiratory Burn Risk",
            requiredPpe = "Chemical splash goggles, acid-resistant nitrile/neoprene gloves, closed-toe footwear",
            handlingSteps = listOf(
                "Stand upwind before opening carboy cap; avoid inhaling fuming vapors.",
                "Never pour near deck stone/travertine without rinsing splashes immediately.",
                "Pour slowly at knee height directly over deep-end return stream with pump running.",
                "Rinse measuring pitcher in pool water and re-cap carboy tightly before loading onto truck."
            ),
            emergencyResponse = "Skin/Eye contact: Flush immediately with continuous potable water for 15+ minutes and seek medical evaluation. Spill on concrete: Neutralize with sodium bicarbonate (baking soda), then rinse thoroughly."
        ),
        ChemicalSafetyProcedure(
            id = "safe_chlorine_segregation",
            title = "Liquid Chlorine & Cal-Hypo Segregation (Zero-Mix Rule)",
            hazardClass = "Strong Oxidizer — Toxic Chlorine Gas Hazard if Mixed with Acid",
            requiredPpe = "Splash goggles, chemical-resistant gloves, dedicated clean dry scoop per chemical",
            handlingSteps = listOf(
                "Never use the same measuring cup for acid, liquid bleach, cal-hypo, and trichlor.",
                "Store dry cal-hypo tightly sealed in cool, dry, elevated truck bins away from moisture and acids.",
                "Never add trichlor pucks to a feeder that previously held cal-hypo (explosive nitrogen trichloride risk)."
            ),
            emergencyResponse = "Accidental gas release: Evacuate upwind immediately, call 911/HAZMAT if indoors or persistent plume, and do not re-enter without ventilation clearance."
        ),
        ChemicalSafetyProcedure(
            id = "safe_truck_dot",
            title = "Service Truck Loading, Ventilation & Spill Kit Readiness",
            hazardClass = "DOT Hazardous Materials Transport Compliance",
            requiredPpe = "Work gloves, splash goggles, accessible 2-bottle eyewash + SDS packet in cab",
            handlingSteps = listOf(
                "Strap all chlorine carboys and acid jugs in separate secondary containment totes.",
                "Keep bed cover ventilated so heat buildup does not pressurize bleach jugs.",
                "Inspect spill kit weekly: absorbent pads, baking soda, trash bags, and potable rinse water."
            ),
            emergencyResponse = "Roadway spill: Pull safely off traffic lane, isolate area, contain runoff away from storm drains using spill kit, and notify dispatch immediately."
        )
    )

    /**
     * Practice/local quiz grader: evaluates score & pass-threshold feedback for study purposes
     * WITHOUT issuing an authoritative certificate code. Authoritative certification is issued
     * exclusively by Firebase Cloud Functions (`submitAcademyQuizAttempt`).
     */
    fun gradePracticeQuiz(
        module: TrainingModuleDefinition,
        selectedAnswers: Map<String, Int>
    ): QuizGradingResult {
        val total = module.quiz.size.coerceAtLeast(1)
        val correct = module.quiz.count { q -> selectedAnswers[q.id] == q.correctIndex }
        val pct = ((correct.toDouble() / total.toDouble()) * 100.0).toInt()
        val threshold = module.passThresholdPercent.coerceIn(70, 100)
        val passed = pct >= threshold
        return QuizGradingResult(
            correctCount = correct,
            totalQuestions = total,
            scorePercent = pct,
            passed = passed,
            certificateCode = ""
        )
    }

    /**
     * Returns true ONLY when a training progress record has been authoritatively verified by
     * Firebase Cloud Functions (`CONFIRMED_FIREBASE` / legacy `CONFIRMED_SERVER`) with a
     * non-blank server-issued certificate code.
     */
    fun isAuthoritativelyCertified(record: TechnicianTrainingProgress): Boolean {
        return record.passed &&
            CloudAcademySyncClient.isFirebaseConfirmedStatus(record.syncStatus) &&
            record.certificateCode.isNotBlank()
    }

    fun gradeQuiz(
        module: TrainingModuleDefinition,
        selectedAnswers: Map<String, Int>,
        technicianName: String
    ): QuizGradingResult {
        val total = module.quiz.size.coerceAtLeast(1)
        val correct = module.quiz.count { q -> selectedAnswers[q.id] == q.correctIndex }
        val pct = ((correct.toDouble() / total.toDouble()) * 100.0).toInt()
        val threshold = module.passThresholdPercent.coerceIn(70, 100)
        val passed = pct >= threshold
        val code = if (passed) {
            val initials = technicianName.trim().split(" ")
                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                .joinToString("").ifBlank { "RP" }
            val tierTag = if (module.track.contains("Advanced", ignoreCase = true)) "ADV" else "CORE"
            "RPTA-$tierTag-${module.id.takeLast(4).uppercase(Locale.US)}-$initials-${(System.currentTimeMillis() % 10000).toString().padStart(4, '0')}"
        } else ""
        return QuizGradingResult(
            correctCount = correct,
            totalQuestions = total,
            scorePercent = pct,
            passed = passed,
            certificateCode = code
        )
    }

    /**
     * Authoritative identity matcher: matches strictly by tenantId + technicianId (or linkedAuthUid)
     * when present, falling back to case-insensitive display name ONLY for legacy records lacking technicianId.
     */
    fun matchesTechnician(
        record: TechnicianTrainingProgress,
        technicianName: String,
        technicianId: String = "",
        tenantId: String = "",
        linkedAuthUid: String = ""
    ): Boolean {
        if (tenantId.isNotBlank() && record.tenantId.isNotBlank() && record.tenantId != tenantId) {
            return false
        }
        val wantId = technicianId.trim()
        val altUid = linkedAuthUid.trim()
        val recId = record.technicianId.trim()
        if (recId.isNotBlank()) {
            if (wantId.isNotBlank() && recId == wantId) return true
            if (altUid.isNotBlank() && recId == altUid) return true
            return false
        }
        return record.technicianName.equals(technicianName.trim(), ignoreCase = true)
    }

    fun safetyAckKey(
        procedureId: String,
        technicianId: String = "",
        technicianName: String = "",
        tenantId: String = ""
    ): String {
        val cleanProc = procedureId.trim()
        val cleanTechId = technicianId.trim()
        val cleanTenant = tenantId.trim()
        return when {
            cleanTenant.isNotBlank() && cleanTechId.isNotBlank() -> "$cleanTenant::$cleanTechId::$cleanProc"
            cleanTechId.isNotBlank() -> "$cleanTechId::$cleanProc"
            else -> "${technicianName.trim()}::$cleanProc"
        }
    }

    fun hasSafetyAck(
        safetyAcknowledgments: Map<String, Long>,
        procedureId: String,
        technicianName: String,
        technicianId: String = "",
        tenantId: String = "",
        linkedAuthUid: String = ""
    ): Boolean = getSafetyAckTimestamp(
        safetyAcknowledgments = safetyAcknowledgments,
        procedureId = procedureId,
        technicianName = technicianName,
        technicianId = technicianId,
        tenantId = tenantId,
        linkedAuthUid = linkedAuthUid
    ) != null

    fun getSafetyAckTimestamp(
        safetyAcknowledgments: Map<String, Long>,
        procedureId: String,
        technicianName: String,
        technicianId: String = "",
        tenantId: String = "",
        linkedAuthUid: String = ""
    ): Long? {
        val cleanProc = procedureId.trim()
        val cleanTechId = technicianId.trim()
        val cleanAuthUid = linkedAuthUid.trim()
        val cleanTenant = tenantId.trim()
        if (cleanTenant.isNotBlank()) {
            if (cleanTechId.isNotBlank()) {
                safetyAcknowledgments["$cleanTenant::$cleanTechId::$cleanProc"]?.let { return it }
            }
            if (cleanAuthUid.isNotBlank()) {
                safetyAcknowledgments["$cleanTenant::$cleanAuthUid::$cleanProc"]?.let { return it }
            }
        }
        if (cleanTechId.isNotBlank()) {
            safetyAcknowledgments["$cleanTechId::$cleanProc"]?.let { return it }
        }
        if (cleanAuthUid.isNotBlank()) {
            safetyAcknowledgments["$cleanAuthUid::$cleanProc"]?.let { return it }
        }
        return safetyAcknowledgments["${technicianName.trim()}::$cleanProc"]
    }

    fun calculateTechnicianReadinessPercent(
        technicianName: String,
        progressList: List<TechnicianTrainingProgress>,
        technicianId: String = "",
        tenantId: String = "",
        linkedAuthUid: String = ""
    ): Int {
        if (MODULES.isEmpty()) return 100
        val passedIds = progressList
            .filter {
                matchesTechnician(it, technicianName, technicianId, tenantId, linkedAuthUid) &&
                    isAuthoritativelyCertified(it)
            }
            .map { it.moduleId }
            .toSet()
        return ((passedIds.size.toDouble() / MODULES.size.toDouble()) * 100.0).toInt()
    }

    fun calculateTechnicianXp(
        technicianName: String,
        progressList: List<TechnicianTrainingProgress>,
        safetyAcknowledgments: Map<String, Long> = emptyMap(),
        technicianId: String = "",
        tenantId: String = "",
        linkedAuthUid: String = ""
    ): Int {
        val passedIds = progressList
            .filter {
                matchesTechnician(it, technicianName, technicianId, tenantId, linkedAuthUid) &&
                    isAuthoritativelyCertified(it)
            }
            .map { it.moduleId }
            .toSet()
        val moduleXp = MODULES.filter { it.id in passedIds }.sumOf { it.xpPoints }
        val safetyXp = CHEMICAL_SAFETY_PROCEDURES.count {
            hasSafetyAck(safetyAcknowledgments, it.id, technicianName, technicianId, tenantId, linkedAuthUid)
        } * 40
        return moduleXp + safetyXp
    }

    fun computeCareerTier(xp: Int): TechCareerTier = when {
        xp >= 1100 -> TechCareerTier("Master Pool Specialist", 4, xp, 1320, "Academy Mastered", "Elite chemical, hydraulics & compliance expert")
        xp >= 600 -> TechCareerTier("Senior Diagnostics Tech", 3, xp, 1100, "Master Pool Specialist", "Advanced troubleshooting, salt & heater certified")
        xp >= 300 -> TechCareerTier("Certified Route Tech", 2, xp, 600, "Senior Diagnostics Tech", "Core water balance & safety procedures certified")
        else -> TechCareerTier("Field Apprentice", 1, xp, 300, "Certified Route Tech", "Complete Core Foundation courses to level up")
    }

    /**
     * Computes Langelier Saturation Index (LSI) using carbonate alkalinity (CYA-adjusted),
     * temperature (°F), calcium hardness (ppm), pH, and TDS (ppm).
     */
    fun calculateLsi(
        ph: Double,
        tempF: Double,
        calciumPpm: Double,
        alkalinityPpm: Double,
        cyaPpm: Double = 40.0,
        tdsPpm: Double = 1000.0
    ): Pair<Double, String> {
        val tempC = (tempF - 32.0) * 5.0 / 9.0
        val carbAlk = (alkalinityPpm - cyaPpm * 0.33).coerceAtLeast(1.0)
        val ch = calciumPpm.coerceAtLeast(1.0)
        val tds = tdsPpm.coerceAtLeast(1.0)
        val a = (log10(tds) - 1.0) / 10.0
        val b = -13.12 * log10(tempC + 273.15) + 34.55
        val c = log10(ch) - 0.4
        val d = log10(carbAlk)
        val pHs = (9.3 + a + b) - (c + d)
        val lsi = ph - pHs
        val verdict = when {
            lsi < -0.30 -> "Aggressive / Corrosive (etch risk)"
            lsi > 0.30 -> "Scale-Forming (calcium buildup risk)"
            else -> "Balanced (plaster & equipment safe)"
        }
        return lsi to verdict
    }
}

// =============================================================================
// 4. UNIFIED COMMUNICATIONS CENTER ENGINE
// =============================================================================

object UnifiedCommsEngine {
    val AI_REPLY_SCENARIOS: List<Pair<String, String>> = listOf(
        "Green Pool Follow-Up" to "Customer called asking why the pool turned slightly cloudy after heavy Florida rain and when we can clear it.",
        "Repair Estimate Question" to "Customer asked for a quick explanation of our pump/filter repair estimate and how soon we can install once approved.",
        "Billing / Invoice Check" to "Customer asked about their recent monthly pool service invoice and how to set up autopay.",
        "Gate / Pet Access Reminder" to "Technician couldn't access the backyard gate today and needs to coordinate access for a return visit.",
        "Storm Schedule Update" to "Customer asked when their pool will be serviced following this week's tropical weather."
    )

    fun isChannelPermitted(
        consent: CustomerCommunicationConsent?,
        channel: CommChannel,
        isEmergency: Boolean = false
    ): Boolean {
        val effective = consent ?: return true
        return when {
            isEmergency -> effective.stormEmergencyAlertsOptIn
            channel == CommChannel.SMS -> effective.smsServiceAlertsOptIn
            channel == CommChannel.EMAIL -> effective.emailReportsAndBillingOptIn
            else -> true
        }
    }

    suspend fun draftAiAssistedReply(
        customer: Customer,
        channel: CommChannel,
        customerInquiry: String,
        companyName: String
    ): Pair<String, Boolean> {
        val prompt = buildString {
            appendLine("You are a helpful, courteous office coordinator for $companyName, a professional Florida swimming pool service company.")
            appendLine("Draft a concise, friendly ${channel.label} reply to a pool customer.")
            appendLine("Customer first name: ${customer.name.substringBefore(" ").ifBlank { "there" }}")
            appendLine("Service day: ${customer.serviceDayOfWeek.ifBlank { "scheduled day" }}")
            appendLine("Customer message / scenario: ${customerInquiry.trim()}")
            if (channel == CommChannel.SMS) {
                appendLine("Keep it under 320 characters, warm, clear, and actionable. No markdown.")
            } else {
                appendLine("Write 3–5 clear sentences with a friendly greeting and sign-off from $companyName. No markdown.")
            }
        }

        val gatewayResult = runCatching {
            CentralAiGateway.execute(
                AiGatewayRequest(
                    taskType = AiTaskType.GENERAL_CHAT,
                    promptText = prompt,
                    maxOutputTokens = 384,
                    sensitiveTermsToRedact = listOfNotNull(
                        customer.phone.takeIf { it.isNotBlank() },
                        customer.email.takeIf { it.isNotBlank() },
                        customer.gateCode.takeIf { it.isNotBlank() }
                    )
                )
            )
        }.getOrNull()

        val aiText = gatewayResult?.getOrNull()?.text?.trim()
        if (!aiText.isNullOrBlank()) {
            return aiText to true
        }

        // Deterministic fallback if offline or AI gateway paused
        val firstName = customer.name.substringBefore(" ").ifBlank { "there" }
        val fallback = when (channel) {
            CommChannel.SMS ->
                "Hi $firstName, this is $companyName! Thanks for reaching out regarding your pool (${customer.serviceDayOfWeek.ifBlank { "upcoming" }} route). We've noted your message and our team will follow up shortly with your exact service window."
            else ->
                "Hi $firstName,\n\nThank you for contacting $companyName. We have received your message regarding your pool service and are coordinating with your route technician (${customer.assignedTechnician.ifBlank { "our field team" }}). We will keep you updated promptly and appreciate your business!\n\nWarm regards,\n$companyName"
        }
        return fallback to false
    }
}

// =============================================================================
// 5. INTEGRATION MARKETPLACE ENGINE
// =============================================================================

object IntegrationMarketplaceEngine {
    fun defaultConnectors(
        stripeConfig: StripeConfig = StripeConfig(),
        emailConfig: EmailConfig = EmailConfig(),
        weatherOnline: Boolean = true,
        aiProviderName: String = "Firebase AI Logic"
    ): List<IntegrationConnector> = listOf(
        // Accounting
        IntegrationConnector(
            id = "int_quickbooks",
            name = "QuickBooks Online",
            category = IntegrationCategory.ACCOUNTING,
            description = "Sync monthly pool service invoices, repair estimates, and chemical COGS into QuickBooks chart of accounts.",
            capabilities = listOf("Invoice & Payment Sync", "Customer Ledger Mapping", "IIF / CSV Accounting Export"),
            enabled = false,
            status = IntegrationStatus.AVAILABLE,
            syncMode = "Daily Scheduled Batch",
            endpointOrAccountLabel = "Chart of Accounts • Pool Service Income",
            lastHealthMessage = "Ready to link QuickBooks company file"
        ),
        IntegrationConnector(
            id = "int_xero",
            name = "Xero Accounting",
            category = IntegrationCategory.ACCOUNTING,
            description = "Automated invoice journal export and technician payroll burden reconciliation for Xero.",
            capabilities = listOf("Invoice Export", "Expense Categorization", "Tax Summary"),
            enabled = false,
            status = IntegrationStatus.AVAILABLE,
            syncMode = "Manual / On-Demand",
            lastHealthMessage = "Available in Marketplace"
        ),
        // Payments
        IntegrationConnector(
            id = "int_stripe",
            name = "Stripe Payments & Autopay",
            category = IntegrationCategory.PAYMENTS,
            description = "Accept credit cards, ACH direct debit, and Customer Portal Autopay links directly on repair and monthly invoices.",
            capabilities = listOf("Hosted Checkout Links", "Autopay Enrollment", "Real-Time Paid Status"),
            enabled = stripeConfig.isConnected || stripeConfig.publishableKey.isNotBlank() || stripeConfig.stripeAccountId.isNotBlank(),
            status = if (stripeConfig.isConnected || stripeConfig.publishableKey.isNotBlank() || stripeConfig.stripeAccountId.isNotBlank()) {
                IntegrationStatus.CONNECTED
            } else IntegrationStatus.ATTENTION,
            syncMode = "Real-Time Webhook / Checkout",
            endpointOrAccountLabel = when {
                stripeConfig.stripeAccountId.isNotBlank() -> stripeConfig.stripeAccountId
                stripeConfig.isConnected || stripeConfig.publishableKey.isNotBlank() -> if (stripeConfig.isLiveMode) "Live Mode Connected" else "Test Mode Connected"
                else -> "Configure in Stripe Settings"
            },
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = if (stripeConfig.isConnected || stripeConfig.publishableKey.isNotBlank() || stripeConfig.stripeAccountId.isNotBlank()) {
                "Active Stripe integration ready for invoices"
            } else "Connect Stripe credentials in Admin -> Stripe"
        ),
        IntegrationConnector(
            id = "int_direct_smtp",
            name = "Direct SMTP / Branded Email Relay",
            category = IntegrationCategory.PAYMENTS,
            description = "Deliver branded service reports, estimates, invoices, and storm alerts directly from your company domain.",
            capabilities = listOf("HTML Service Reports", "PDF-Ready Estimates", "Storm Broadcasts"),
            enabled = emailConfig.isConfiguredForDirectSend,
            status = if (emailConfig.isConfiguredForDirectSend) IntegrationStatus.CONNECTED else IntegrationStatus.ATTENTION,
            syncMode = "Instant Transactional",
            endpointOrAccountLabel = emailConfig.senderEmail.ifBlank { "Not configured" },
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = if (emailConfig.isConfiguredForDirectSend) "SMTP relay authenticated" else "Configure SMTP credentials in Settings"
        ),
        // Suppliers
        IntegrationConnector(
            id = "int_scp_poolcorp",
            name = "SCP Distributors / PoolCorp Catalog",
            category = IntegrationCategory.SUPPLIERS,
            description = "Wholesale pump, filter, heater, and salt cell SKU catalog connected directly to the Intelligent Estimating Engine.",
            capabilities = listOf("Wholesale Parts Pricing", "SKU Lookup", "Part Reservation Tracking"),
            enabled = true,
            status = IntegrationStatus.CONNECTED,
            syncMode = "Built-In Catalog + Invoice Price Parser",
            endpointOrAccountLabel = "${IntelligentEstimatingEngine.SUPPLIER_CATALOG.count { it.supplierName.contains("SCP", true) }} Active SKUs",
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = "Catalog synchronized with Intelligent Estimator"
        ),
        IntegrationConnector(
            id = "int_heritage_pool",
            name = "Heritage Pool Supply & HornerXpress",
            category = IntegrationCategory.SUPPLIERS,
            description = "Secondary Florida wholesale parts pricing and invoice cost parser for chemicals, valves, and heaters.",
            capabilities = listOf("Chemical Cost History", "Multi-Vendor Comparison", "Receipt OCR Parsing"),
            enabled = true,
            status = IntegrationStatus.CONNECTED,
            syncMode = "Built-In Catalog + Receipt Parser",
            endpointOrAccountLabel = "${IntelligentEstimatingEngine.SUPPLIER_CATALOG.count { !it.supplierName.contains("SCP", true) }} Active SKUs",
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = "Florida distributor pricing active"
        ),
        // Mapping
        IntegrationConnector(
            id = "int_mapping_routes",
            name = "Route Optimization & Turn-by-Turn Maps",
            category = IntegrationCategory.MAPPING,
            description = "Stop sequencing, ETA computation, address autocomplete, and 1-tap navigation handoff for field trucks.",
            capabilities = listOf("Nearest-Neighbor Route Optimization", "Live ETA", "Address Autocomplete"),
            enabled = true,
            status = IntegrationStatus.CONNECTED,
            syncMode = "Real-Time Field Sync",
            endpointOrAccountLabel = "RouteOptimizer + Native Maps Handoff",
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = "Routing & GPS dispatch operational"
        ),
        // Weather
        IntegrationConnector(
            id = "int_weather_radar",
            name = "Live Florida Weather & Storm Radar",
            category = IntegrationCategory.WEATHER,
            description = "Real-time temperature, rain probability, wind gusts, and storm alerts feeding Hurricane & Storm Management.",
            capabilities = listOf("Live Conditions & Radar", "Severe Weather Banners", "Storm Prep Triggers"),
            enabled = true,
            status = if (weatherOnline) IntegrationStatus.CONNECTED else IntegrationStatus.CONFIGURED,
            syncMode = "10-Minute Polling",
            endpointOrAccountLabel = "Open-Meteo + Storm Readiness Engine",
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = "Weather telemetry connected"
        ),
        // AI Providers
        IntegrationConnector(
            id = "int_firebase_ai",
            name = "Central AI Gateway ($aiProviderName)",
            category = IntegrationCategory.AI_PROVIDERS,
            description = "Server-side Gemini model routing with PII redaction, token/spend governance, data-plate OCR, and AI comms drafting.",
            capabilities = listOf("Equipment Plate Vision", "AI Customer Replies", "Dispatch & QA Summaries"),
            enabled = true,
            status = IntegrationStatus.CONNECTED,
            syncMode = "App Check Server-Side Auth",
            endpointOrAccountLabel = "CentralAiGateway • Zero Client API Keys",
            lastSyncMillis = System.currentTimeMillis(),
            lastHealthMessage = "AI Gateway operational with PII redaction"
        )
    )

    fun mergeWithLiveStatuses(
        saved: List<IntegrationConnector>,
        stripeConfig: StripeConfig,
        emailConfig: EmailConfig
    ): List<IntegrationConnector> {
        val defaults = defaultConnectors(stripeConfig = stripeConfig, emailConfig = emailConfig)
        if (saved.isEmpty()) return defaults
        val savedById = saved.associateBy { it.id }
        return defaults.map { def ->
            val existing = savedById[def.id] ?: return@map def
            when (def.id) {
                "int_stripe" -> existing.copy(
                    enabled = def.enabled || existing.enabled,
                    status = if (def.status == IntegrationStatus.CONNECTED) IntegrationStatus.CONNECTED else existing.status,
                    endpointOrAccountLabel = def.endpointOrAccountLabel
                )
                "int_direct_smtp" -> existing.copy(
                    enabled = def.enabled || existing.enabled,
                    status = if (def.status == IntegrationStatus.CONNECTED) IntegrationStatus.CONNECTED else existing.status,
                    endpointOrAccountLabel = def.endpointOrAccountLabel
                )
                else -> existing
            }
        }
    }
}

// =============================================================================
// 6. DIGITAL DOCUMENT MANAGEMENT ENGINE
// =============================================================================

object DocumentManagementEngine {

    fun defaultDocuments(companyName: String): List<DigitalDocumentRecord> = listOf(
        // Service Agreements
        DigitalDocumentRecord(
            id = "doc_tpl_weekly_agreement",
            title = "Residential Weekly Pool Service Agreement",
            category = DigitalDocumentCategory.SERVICE_AGREEMENT,
            relatedEntityName = "Standard Customer Template",
            summary = "Monthly recurring service scope, chemical inclusion, gate access, storm pause terms, and billing authorization.",
            bodyContent = """
                1. SERVICE SCOPE: $companyName agrees to provide weekly swimming pool maintenance including water chemistry testing and balancing, skimming surface debris, brushing walls/steps, emptying skimmer and pump baskets, and visual equipment inspection.
                2. ACCESS & PETS: Client agrees to maintain unlocked gate access on the scheduled service day and secure pets indoors during the service window.
                3. HURRICANE & SEVERE WEATHER: During named Florida tropical storms or hurricanes, routes may shift for crew safety. Post-storm heavy debris extraction or flood equipment repairs are quoted separately via digital estimate approval.
                4. BILLING & REPAIRS: Monthly service is billed in advance. Non-routine equipment repairs require written or digital signature approval prior to installation.
            """.trimIndent(),
            version = "2026.1",
            requiresSignature = true
        ),
        DigitalDocumentRecord(
            id = "doc_tpl_commercial_contract",
            title = "Commercial Pool FAC 64E-9 Maintenance Agreement",
            category = DigitalDocumentCategory.SERVICE_AGREEMENT,
            relatedEntityName = "Commercial HOA / Resort Template",
            summary = "Florida Dept. of Health compliant commercial service schedule, chemical logging, corrective closure notices, and liability terms.",
            bodyContent = """
                1. REGULATORY COMPLIANCE: $companyName will perform scheduled water chemistry checks and safety audits aligned with Florida Administrative Code Chapter 64E-9.
                2. IMMEDIATE CLOSURE AUTHORITY: If main drain visibility, VGB drain cover integrity, gate latching, or sanitizer minimums fail regulatory thresholds, Client authorizes immediate temporary closure signage until corrected.
                3. CPO DOCUMENTATION: Digital inspection logs and corrective action packets will be maintained and downloadable for county health inspector review.
            """.trimIndent(),
            version = "2026.1",
            requiresSignature = true
        ),
        // Safety Data Sheets (OSHA / HAZCOM)
        DigitalDocumentRecord(
            id = "doc_sds_liquid_chlorine",
            title = "SDS: Liquid Chlorine (Sodium Hypochlorite 12.5%)",
            category = DigitalDocumentCategory.SAFETY_DATA_SHEET,
            relatedEntityName = "UN 1791 • Class 8 Corrosive / Oxidizer",
            summary = "NFPA Health 3 / Fire 0 / Reactivity 1. Causes severe skin burns & eye damage. Never mix with muriatic acid or ammonia.",
            bodyContent = """
                PRODUCT: Sodium Hypochlorite Solution (10%–12.5% Available Chlorine)
                HAZARD STATEMENTS: Causes severe skin burns and eye damage. Contact with acids liberates toxic chlorine gas. Very toxic to aquatic life.
                PPE REQUIRED: Chemical splash goggles, nitrile/neoprene gloves, protective footwear.
                FIRST AID: Eyes — flush with water for 15–20 minutes, remove contact lenses, seek immediate medical help. Inhalation — move to fresh air immediately.
                STORAGE: Store in cool, shaded, ventilated containment strictly separated from acids and organic materials.
            """.trimIndent(),
            version = "OSHA GHS Rev.4"
        ),
        DigitalDocumentRecord(
            id = "doc_sds_muriatic_acid",
            title = "SDS: Muriatic Acid (Hydrochloric Acid 31.45%)",
            category = DigitalDocumentCategory.SAFETY_DATA_SHEET,
            relatedEntityName = "UN 1789 • Class 8 Corrosive",
            summary = "NFPA Health 3 / Fire 0 / Reactivity 1. Fuming corrosive acid. Reacts violently with chlorine/hypochlorite to generate lethal gas.",
            bodyContent = """
                PRODUCT: Hydrochloric Acid / Muriatic Acid (20° Baumé / 31.45%)
                HAZARD STATEMENTS: Causes severe skin burns, eye damage, and respiratory tract irritation. Corrosive to metals and stone.
                PPE REQUIRED: Indirect-vent chemical splash goggles, acid-resistant gloves, upwind positioning.
                SPILL RESPONSE: Neutralize small spills carefully with sodium bicarbonate (baking soda) or soda ash; flush neutralized residue with abundant water away from storm drains.
                INCOMPATIBILITIES: NEVER contact sodium hypochlorite, cal-hypo, trichlor, or strong bases.
            """.trimIndent(),
            version = "OSHA GHS Rev.4"
        ),
        DigitalDocumentRecord(
            id = "doc_sds_cal_hypo",
            title = "SDS: Calcium Hypochlorite Granular Shock (68%–73%)",
            category = DigitalDocumentCategory.SAFETY_DATA_SHEET,
            relatedEntityName = "UN 2880 • Class 5.1 Oxidizer",
            summary = "Strong dry oxidizer. Keep bone dry; never mix with trichlor/dichlor tablets or acids.",
            bodyContent = """
                PRODUCT: Calcium Hypochlorite Hydrated (Granular Pool Shock)
                HAZARD STATEMENTS: May intensify fire; oxidizer. Harmful if swallowed. Causes severe skin burns and eye damage.
                HANDLING: Always add chemical to water (never water to dry chemical). Use clean, dry, dedicated scoop.
                STORAGE: Keep tightly sealed in cool dry container off the floor and away from trichlor/acid.
            """.trimIndent(),
            version = "OSHA GHS Rev.4"
        ),
        DigitalDocumentRecord(
            id = "doc_sds_bicarb",
            title = "SDS: Sodium Bicarbonate (Alkalinity Increaser)",
            category = DigitalDocumentCategory.SAFETY_DATA_SHEET,
            relatedEntityName = "Non-Regulated • Alkalinity Buffer",
            summary = "Low-hazard white powder used to raise Total Alkalinity and neutralize minor acid spills.",
            bodyContent = """
                PRODUCT: Sodium Bicarbonate (NaHCO3)
                HAZARD STATEMENTS: May cause mild mechanical eye irritation or dust irritation if inhaled in large clouds.
                FIRST AID: Rinse eyes with clean water for 10 minutes.
                SPILL USE: Effective neutralizer for accidental muriatic acid splashes on pool decks.
            """.trimIndent(),
            version = "OSHA GHS Rev.4"
        ),
        // Employee Document Template
        DigitalDocumentRecord(
            id = "doc_emp_handbook",
            title = "Field Technician Safety, Fleet & Chemical Handling Policy",
            category = DigitalDocumentCategory.EMPLOYEE_DOCUMENT,
            relatedEntityName = "All Field Technicians",
            summary = "Annual employee sign-off covering service vehicle safety, OSHA chemical segregation, customer gate security, and data privacy.",
            bodyContent = """
                1. FLEET & DRIVING: Maintain a valid driver's license, secure all truck chemical totes before moving, and zero texting while driving.
                2. CHEMICAL SAFETY: Follow the Zero-Mix Rule between acid and chlorine at all times and wear required PPE when pouring acids or shock.
                3. PROPERTY SECURITY: Always verify backyard gates latch closed behind you and confirm pets remain safe.
                4. QUALITY DOCUMENTATION: Capture clear service/repair proof photos and accurate water chemistry readings at every stop.
            """.trimIndent(),
            version = "2026.1",
            requiresSignature = true
        )
    )

    fun computeSignatureDigest(
        documentId: String,
        signerName: String,
        signedAtMillis: Long,
        bodyContent: String
    ): String {
        val raw = "$documentId|${signerName.trim()}|$signedAtMillis|${bodyContent.hashCode()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02X".format(it) }
    }

    fun buildPrintableDocumentHtml(
        doc: DigitalDocumentRecord,
        companyName: String
    ): String {
        val df = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US)
        fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val formattedBody = esc(doc.bodyContent).replace("\n", "<br/>")
        val sigBlock = if (doc.isSigned) {
            """
            <div class="sig-box">
              <div style="font-weight:700;color:#047857;">ELECTRONICALLY SIGNED &amp; VERIFIED</div>
              <div>Signer: <strong>${esc(doc.signedByName)}</strong></div>
              <div>Timestamp: ${esc(df.format(Date(doc.signedAtMillis)))}</div>
              <div>Verification Digest: <code>${esc(doc.signatureDigest)}</code></div>
            </div>
            """.trimIndent()
        } else {
            """
            <div class="sig-box" style="border-color:#CBD5E1;background:#F8FAFC;">
              <div>Status: <strong>${if (doc.requiresSignature) "Pending Electronic Signature" else "Reference / Official Document"}</strong></div>
            </div>
            """.trimIndent()
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <style>
            body { font-family: Arial, sans-serif; color: #0F172A; margin: 28px; font-size: 13px; line-height: 1.5; }
            .header { border-bottom: 2px solid #0284C7; padding-bottom: 10px; margin-bottom: 16px; }
            .brand { color: #0284C7; font-size: 12px; font-weight: 700; letter-spacing: 0.8px; text-transform: uppercase; }
            h1 { margin: 4px 0; font-size: 20px; color: #0F172A; }
            .meta { color: #475569; font-size: 12px; }
            .body { margin: 18px 0; padding: 14px; background: #FFFFFF; border: 1px solid #E2E8F0; border-radius: 8px; }
            .sig-box { margin-top: 18px; padding: 12px; border: 1.5px solid #10B981; background: #ECFDF5; border-radius: 8px; }
          </style>
        </head>
        <body>
          <div class="header">
            <div class="brand">${esc(companyName)} • ${esc(doc.category.label)}</div>
            <h1>${esc(doc.title)}</h1>
            <div class="meta">Version ${esc(doc.version)} • Account/Subject: ${esc(doc.relatedEntityName.ifBlank { companyName })} • Generated ${esc(df.format(Date()))}</div>
          </div>
          <p><strong>Summary:</strong> ${esc(doc.summary)}</p>
          <div class="body">$formattedBody</div>
          $sigBlock
        </body>
        </html>
        """.trimIndent()
    }
}
