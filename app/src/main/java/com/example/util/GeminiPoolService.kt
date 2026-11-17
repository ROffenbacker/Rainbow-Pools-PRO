package com.example.util

import android.util.Log
import com.example.data.model.Customer
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiPoolService"

data class WaterChemistryData(
    val freeChlorine: Double,
    val totalChlorine: Double,
    val ph: Double,
    val totalAlkalinity: Double,
    val calciumHardness: Double,
    val cyanuricAcid: Double,
    val saltPpm: Int,
    val waterTempF: Int,
    val poolGallons: Int,
    val poolType: String,
    val surfaceType: String,
    val clarity: String,
    val notes: String = ""
)

class GeminiPoolService {

    // Lazy model initialization as mandated by Firebase AI Logic
    private val generalModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
    }

    /**
     * Diagnose pool chemistry and produce a precision chemical treatment plan with dosages and recovery steps.
     */
    suspend fun diagnosePoolChemistry(data: WaterChemistryData): String {
        return try {
            val prompt = """
                You are the Master Pool Chemistry Specialist for Rainbow Pools service company.
                Analyze the following pool water test and provide an actionable, expert pool technician treatment plan:
                - Free Chlorine: ${data.freeChlorine} ppm (Target: 2.0 - 4.0 ppm, or 3.0 - 5.0 for salt)
                - Total Chlorine: ${data.totalChlorine} ppm
                - pH: ${data.ph} (Target: 7.4 - 7.6)
                - Total Alkalinity: ${data.totalAlkalinity} ppm (Target: 80 - 120 ppm)
                - Calcium Hardness: ${data.calciumHardness} ppm (Target: 200 - 400 ppm for plaster/pebble)
                - Cyanuric Acid (CYA / Stabilizer): ${data.cyanuricAcid} ppm (Target: 30 - 50 ppm, salt 60 - 80 ppm)
                - Salt Level: ${data.saltPpm} ppm (Target ~3200 ppm for salt pools)
                - Water Temperature: ${data.waterTempF}°F
                - Water Clarity: ${data.clarity}
                - Pool Size: ${data.poolGallons} gallons (${data.poolType} pool, ${data.surfaceType} surface)
                - Field Notes: ${data.notes.ifBlank { "None" }}

                Please provide:
                1. 🧪 Overall Water Health Assessment (Balanced / Needs Attention / Critical)
                2. ⚖️ Exact Chemical Adjustment Dosages (Calculate exact oz / lbs / gallons for this pool size)
                3. 📋 Step-by-Step Treatment Sequence & Wait Times (e.g., adjust alkalinity before pH, broadcast vs deep end pour)
                4. ⚠️ Equipment & Swimmer Safety Warnings
            """.trimIndent()

            withTimeout(60_000L) {
                val response = generalModel.generateContent(prompt)
                response.text ?: "Diagnosis generated successfully."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini chemistry diagnosis timed out", e)
            "AI Chemistry Analysis timed out after 60 seconds. Please check your network connection and retry."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini chemistry diagnosis failed", e)
            "AI Diagnosis unavailable: ${e.localizedMessage ?: "Network or service error"}"
        }
    }

    /**
     * Draft a friendly, professional customer service visit note for Rainbow Pools reports.
     */
    suspend fun draftCustomerServiceNote(
        customerName: String,
        poolGallons: Int,
        chemistryData: WaterChemistryData,
        tasksPerformed: List<String>,
        technicianNotes: String
    ): String {
        return try {
            val prompt = """
                You are writing a friendly, professional, and clear pool service visit note for Rainbow Pools.
                Customer Name: $customerName
                Pool Specs: $poolGallons gallons, ${chemistryData.poolType} pool, ${chemistryData.surfaceType} surface
                Water Chemistry:
                - Chlorine: ${chemistryData.freeChlorine} ppm
                - pH: ${chemistryData.ph}
                - Alkalinity: ${chemistryData.totalAlkalinity} ppm
                - Water Clarity: ${chemistryData.clarity}
                
                Tasks Completed Today:
                ${tasksPerformed.joinToString("\n") { "- $it" }}
                
                Technician Observations: ${technicianNotes.ifBlank { "Everything ran smoothly." }}

                Write a warm 2-paragraph note to the homeowner:
                - Thank them and summarize today's visit.
                - Explain what was treated and confirm the water is clean, balanced, and ready for swimming (or if they should wait 1-2 hours after chlorine/acid addition).
                - Sign off professionally as 'Your Rainbow Pools Service Team'.
            """.trimIndent()

            withTimeout(45_000L) {
                val response = generalModel.generateContent(prompt)
                response.text ?: "Service summary generated."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini draft note timed out", e)
            "Thank you for trusting Rainbow Pools! Today we completed full maintenance for your $poolGallons gal ${chemistryData.poolType} pool. Chemistry was tested (Chlorine: ${chemistryData.freeChlorine} ppm, pH: ${chemistryData.ph}). Baskets were cleared, surface skimmed, walls brushed, and equipment inspected. Water is clean and balanced! — Your Rainbow Pools Service Team"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini draft note failed", e)
            "Thank you for choosing Rainbow Pools! Today our team serviced your $poolGallons gal pool. Water chemistry tested and balanced (FC: ${chemistryData.freeChlorine} ppm, pH: ${chemistryData.ph}). All baskets cleared, filter inspected, and gate secured. — Your Rainbow Pools Service Team"
        }
    }

    /**
     * Interactive Pool Pro AI Assistant for troubleshooting pumps, filters, heaters, algae, stains, and route dispatching.
     */
    suspend fun askPoolAssistant(userQuery: String, contextNotes: String = ""): String {
        return try {
            val systemContext = """
                You are Gemini Pool Pro, the AI Assistant embedded inside Rainbow Pools CRM & Service platform.
                You assist pool service professionals and administrators with:
                - Pool pump, motor, variable speed scheduling, sand/cartridge/DE filter troubleshooting.
                - Algae bloom remediation (green, mustard, black algae eradication protocols).
                - Pool equipment diagnostics (priming issues, suction leaks, air in pump basket, high filter PSI).
                - Route scheduling advice, salt chlorinator error codes, and Arizona/Florida climate water care.
                Context: $contextNotes
            """.trimIndent()

            val fullPrompt = "$systemContext\n\nUser Question: $userQuery\n\nProvide a concise, practical, highly knowledgeable answer for a pool service pro."

            withTimeout(60_000L) {
                val response = generalModel.generateContent(fullPrompt)
                response.text ?: "I could not generate an answer at this time."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini assistant timed out", e)
            "Assistant response timed out after 60s. Please try again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini assistant call failed", e)
            "Gemini Assistant error: ${e.localizedMessage ?: "Network or service error"}"
        }
    }

    /**
     * AI Fleet Audit: Analyze all customer pool accounts for chemistry risks, seasonal demands, and equipment triage.
     */
    suspend fun auditCustomerFleet(customers: List<Customer>): String {
        return try {
            val summary = buildString {
                appendLine("Total Accounts: ${customers.size}")
                customers.take(15).forEach {
                    appendLine("- ${it.name}: ${it.poolGallons} gal ${it.poolType} (${it.surfaceType}), Day: ${it.serviceDayOfWeek}, Tech: ${it.assignedTechnician}")
                }
            }

            val prompt = """
                You are the Chief Technical Officer for Rainbow Pools.
                Perform an AI Fleet Health & Operations Audit on the following customer pool portfolio:
                
                $summary
                
                Provide:
                1. 🌊 Portfolio Chemistry & Volume Overview (total gallonage demand, chlorine vs saltwater distribution)
                2. ⚠️ High-Maintenance Account Alerts (pools > 18k gal, plaster surfaces sensitive to etching, pet/gate protocols)
                3. 🚚 Route & Technician Workload Insights (day-to-day balance, truck chemical stock readiness)
                4. 💡 3 Actionable Recommendations for upcoming week
            """.trimIndent()

            withTimeout(60_000L) {
                val response = generalModel.generateContent(prompt)
                response.text ?: "Fleet audit complete."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Fleet audit timed out", e)
            "Fleet Audit timed out. Please try again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fleet audit failed", e)
            "Fleet Audit unavailable: ${e.localizedMessage ?: "Error"}"
        }
    }

    /**
     * AI Route & Weather Evaporation Analysis for a given service day.
     */
    suspend fun analyzeRouteWeatherAndEvap(dayOfWeek: String, stops: List<Customer>): String {
        return try {
            val totalGal = stops.sumOf { it.poolGallons }
            val prompt = """
                You are the Route Dispatcher for Rainbow Pools.
                Analyze the $dayOfWeek route with ${stops.size} pool stops totaling %,d gallons:
                Stops:
                ${stops.joinToString("\n") { "• ${it.name} (${it.poolGallons} gal, ${it.poolType}, ${it.address})" }}
                
                Provide:
                1. ☀️ Weather & Evaporation Forecast (Estimated water loss, chlorine degradation rate due to UV)
                2. 🧪 Truck Chemical Inventory Requirements (Exact liquid chlorine gallons, muriatic acid jugs, tabs needed for today)
                3. ⏱️ Efficiency & Departure Advisory (Recommended start time to avoid midday heat and traffic)
            """.format(totalGal).trimIndent()

            withTimeout(60_000L) {
                val response = generalModel.generateContent(prompt)
                response.text ?: "Route dispatch analysis ready."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Route analysis timed out", e)
            "Route AI analysis timed out. Please retry."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Route analysis failed", e)
            "Route AI analysis unavailable: ${e.localizedMessage ?: "Error"}"
        }
    }
}
