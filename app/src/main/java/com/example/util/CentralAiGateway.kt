package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

private const val AI_GW_TAG = "CentralAiGateway"

/**
 * Task-specific routing categories handled by the Central AI Gateway.
 * Deterministic financial and chemical dosage calculations NEVER use LLM inference.
 */
enum class AiTaskType(
    val label: String,
    val defaultPrimaryModel: String,
    val defaultFallbackModel: String,
    val estimatedCostPerCallUsd: Double
) {
    CHEMISTRY_DIAGNOSIS(
        label = "Water Chemistry Treatment Explanation",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        estimatedCostPerCallUsd = 0.0025
    ),
    DISPATCH_ASSISTANT(
        label = "Dispatch & Route Proposal Assistant",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        estimatedCostPerCallUsd = 0.0030
    ),
    EQUIPMENT_DATA_PLATE(
        label = "Equipment Data-Plate Vision Extraction",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        estimatedCostPerCallUsd = 0.0045
    ),
    QA_OBSERVATION_SUMMARY(
        label = "Non-Punitive QA Observation Summary",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        estimatedCostPerCallUsd = 0.0012
    ),
    EXECUTIVE_BRIEFING(
        label = "Executive BI Narrative Briefing",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        estimatedCostPerCallUsd = 0.0030
    ),
    GENERAL_CHAT(
        label = "Technician & Operations Q&A",
        defaultPrimaryModel = CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        defaultFallbackModel = CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        estimatedCostPerCallUsd = 0.0020
    )
}

data class AiModelRouteConfig(
    val taskType: AiTaskType,
    val primaryModel: String,
    val fallbackModel: String
)

data class AiGatewayPolicyConfig(
    val tenantId: String = "tenant_rainbow_pools",
    val activeProviderId: String = "firebase_ai_logic",
    val dailyCallLimit: Int = 150,
    val monthlySpendLimitUsd: Double = 25.0,
    val redactCustomerPii: Boolean = true,
    val enforcePhotoPiiGuardrail: Boolean = true,
    val enforceDeterministicFinancialAndChemGuardrail: Boolean = true,
    val lastSyncedMillis: Long = 0L,
    val taskRoutes: Map<AiTaskType, AiModelRouteConfig> = AiTaskType.entries.associateWith { task ->
        AiModelRouteConfig(task, task.defaultPrimaryModel, task.defaultFallbackModel)
    }
)

/**
 * Persistent cumulative usage counters kept strictly separate from the bounded 40-entry
 * recent activity log so daily call caps and monthly spend budgets remain exact even
 * when daily volume exceeds 40 requests.
 */
data class AiCumulativeCounters(
    val dayKey: String = currentDayKey(),
    val todayCalls: Int = 0,
    val todayInputTokens: Long = 0L,
    val todayOutputTokens: Long = 0L,
    val monthKey: String = currentMonthKey(),
    val monthCalls: Int = 0,
    val monthSpendUsd: Double = 0.0,
    val monthInputTokens: Long = 0L,
    val monthOutputTokens: Long = 0L,
    val actualTokenTrackedCalls: Int = 0,
    val fallbackCount: Int = 0,
    val failureCount: Int = 0,
    val totalPiiRedactions: Int = 0,
    val photoPrivacyGuardrailCount: Int = 0,
    val lastUpdatedMillis: Long = 0L
) {
    companion object {
        fun currentDayKey(nowMillis: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

        fun currentMonthKey(nowMillis: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date(nowMillis))
    }
}

data class AiGatewayUsageEntry(
    val timestampMillis: Long,
    val taskType: AiTaskType,
    val providerId: String,
    val modelUsed: String,
    val usedFallback: Boolean,
    val succeeded: Boolean,
    val piiRedactionsCount: Int,
    val estimatedCostUsd: Double,
    val latencyMs: Long,
    val errorSummary: String = "",
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    val usedActualTokenMetrics: Boolean = false,
    val photoPrivacyApplied: Boolean = false
)

data class AiGatewayUsageSummary(
    val todayCalls: Int = 0,
    val dailyCallLimit: Int = 150,
    val monthCalls: Int = 0,
    val monthEstimatedSpendUsd: Double = 0.0,
    val monthlySpendLimitUsd: Double = 25.0,
    val todayInputTokens: Long = 0L,
    val todayOutputTokens: Long = 0L,
    val monthInputTokens: Long = 0L,
    val monthOutputTokens: Long = 0L,
    val actualTokenTrackedCalls: Int = 0,
    val fallbackCount: Int = 0,
    val failureCount: Int = 0,
    val totalPiiRedactions: Int = 0,
    val photoPrivacyGuardrailCount: Int = 0,
    val lastSyncedMillis: Long = 0L,
    val recentLogs: List<AiGatewayUsageEntry> = emptyList()
) {
    val isDailyQuotaReached: Boolean get() = todayCalls >= dailyCallLimit
    val isMonthlyBudgetReached: Boolean get() = monthEstimatedSpendUsd >= monthlySpendLimitUsd
    val monthTotalTokens: Long get() = monthInputTokens + monthOutputTokens
    val todayTotalTokens: Long get() = todayInputTokens + todayOutputTokens
}

data class AiGatewayRequest(
    val taskType: AiTaskType,
    val promptText: String,
    val imageBitmap: Bitmap? = null,
    val responseSchema: Schema? = null,
    val maxOutputTokens: Int = 4096,
    val requiredJsonFields: List<String> = emptyList(),
    val sensitiveTermsToRedact: List<String> = emptyList()
)

data class AiGatewayResponse(
    val text: String,
    val providerId: String,
    val modelUsed: String,
    val usedFallback: Boolean,
    val piiRedactionsCount: Int,
    val estimatedCostUsd: Double,
    val latencyMs: Long,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    val usedActualTokenMetrics: Boolean = false,
    val photoPrivacyApplied: Boolean = false
)

/**
 * Structured output returned by an [AiProvider], carrying both generated text and
 * actual token consumption reported by the backend when available.
 */
data class AiProviderResult(
    val text: String,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null
)

/**
 * Provider-independent AI backend interface so additional server-side AI providers
 * can be plugged in without modifying any screen, ViewModel, or domain engine.
 */
interface AiProvider {
    val providerId: String
    val displayName: String
    val usesServerSideAuthOnly: Boolean
    val supportedModels: Set<String>

    suspend fun generate(
        modelName: String,
        promptText: String,
        imageBitmap: Bitmap?,
        responseSchema: Schema?,
        maxOutputTokens: Int
    ): AiProviderResult
}

/**
 * Default production provider backed by Firebase AI Logic (`Firebase.ai`) + App Check attestation.
 * Keeps all model credentials server-side (zero client-side API keys).
 */
class FirebaseAiLogicProvider : AiProvider {
    override val providerId: String = "firebase_ai_logic"
    override val displayName: String = "Firebase AI Logic (App Check Server-Side)"
    override val usesServerSideAuthOnly: Boolean = true
    override val supportedModels: Set<String> = setOf(
        CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
        CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
        CentralAiGateway.MODEL_GEMINI_38_FLASH
    )

    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    private fun thinkingLevelForModel(modelName: String): ThinkingLevel = when (modelName) {
        CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE -> ThinkingLevel.MINIMAL
        // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400
        else -> ThinkingLevel.LOW
    }

    internal fun clampMaxOutputTokens(requested: Int): Int = requested.coerceIn(256, 8192)

    private fun resolveModel(
        modelName: String,
        responseSchema: Schema?,
        maxOutputTokens: Int
    ): GenerativeModel {
        require(modelName in supportedModels) {
            "Unsupported model '$modelName' for $displayName. Supported models: ${supportedModels.joinToString()}"
        }
        val level = thinkingLevelForModel(modelName)
        val clampedMaxTokens = clampMaxOutputTokens(maxOutputTokens)
        if (responseSchema != null) {
            return Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    this.responseSchema = responseSchema
                    this.maxOutputTokens = clampedMaxTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            )
        }
        // Enforce maxOutputTokens on unstructured requests as well so output budgets stay bounded.
        return modelCache.getOrPut("$modelName:$level:$clampedMaxTokens") {
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    this.maxOutputTokens = clampedMaxTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            )
        }
    }

    override suspend fun generate(
        modelName: String,
        promptText: String,
        imageBitmap: Bitmap?,
        responseSchema: Schema?,
        maxOutputTokens: Int
    ): AiProviderResult {
        val model = resolveModel(modelName, responseSchema, maxOutputTokens)
        val promptContent: Content = content {
            if (imageBitmap != null) {
                // Bitmap pixel payloads do not carry EXIF/GPS headers; photo PII prompt guardrails
                // are applied upstream by CentralAiGateway before transmission.
                image(imageBitmap)
            }
            text(promptText)
        }
        val buffer = StringBuilder()
        var promptTokens: Int? = null
        var candidateTokens: Int? = null
        var totalTokens: Int? = null

        model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
            chunk.usageMetadata?.let { meta ->
                meta.promptTokenCount.takeIf { it > 0 }?.let { promptTokens = it }
                meta.candidatesTokenCount?.takeIf { it > 0 }?.let { candidateTokens = it }
                meta.totalTokenCount.takeIf { it > 0 }?.let { totalTokens = it }
            }
        }
        return AiProviderResult(
            text = buffer.toString().trim(),
            inputTokens = promptTokens,
            outputTokens = candidateTokens,
            totalTokens = totalTokens ?: if (promptTokens != null || candidateTokens != null) {
                (promptTokens ?: 0) + (candidateTokens ?: 0)
            } else {
                null
            }
        )
    }
}

/**
 * Module E — Central AI Gateway.
 *
 * Centralizes all LLM/vision calls behind a provider-independent [AiProvider] interface with:
 * 1. Provider-validated model selection & task-specific routing
 * 2. Expanded customer PII redaction + photo-privacy guardrails prior to cloud transmission
 * 3. Cumulative daily call & monthly budget enforcement decoupled from the 40-entry display log
 * 4. Actual token consumption tracking with per-model token cost calculation
 * 5. Output-token caps (`maxOutputTokens`) enforced on both structured and unstructured requests
 * 6. Structured JSON validation for schema-constrained outputs
 * 7. Split-timeout transient failover (`25s` primary -> `35s` fallback)
 * 8. Multi-device Firestore policy & usage counter synchronization hooks
 */
object CentralAiGateway {

    const val MODEL_GEMINI_4_HYDROGEN = "gemini-4-hydrogen"
    const val MODEL_GEMINI_35_FLASH_LITE = "gemini-3.5-flash-lite"
    const val MODEL_GEMINI_38_FLASH = "gemini-3.8-flash"

    val SUPPORTED_MODELS: List<String> = listOf(
        MODEL_GEMINI_4_HYDROGEN,
        MODEL_GEMINI_35_FLASH_LITE,
        MODEL_GEMINI_38_FLASH
    )

    // Per-1M-token USD pricing estimates used when actual provider token counts are returned.
    private data class ModelTokenRates(val inputPerMillionUsd: Double, val outputPerMillionUsd: Double)
    private val MODEL_TOKEN_RATES: Map<String, ModelTokenRates> = mapOf(
        MODEL_GEMINI_35_FLASH_LITE to ModelTokenRates(inputPerMillionUsd = 0.10, outputPerMillionUsd = 0.40),
        MODEL_GEMINI_38_FLASH to ModelTokenRates(inputPerMillionUsd = 0.30, outputPerMillionUsd = 2.50),
        MODEL_GEMINI_4_HYDROGEN to ModelTokenRates(inputPerMillionUsd = 0.50, outputPerMillionUsd = 3.00)
    )

    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val PREFS_NAME = "rainbow_central_ai_gateway"
    const val MAX_STORED_LOGS = 40

    private const val PHOTO_PRIVACY_GUARDRAIL_PREFIX =
        "[PRIVACY GUARDRAIL] Extract only technical pool/equipment details from the attached image. " +
            "Ignore and never transcribe personal names, faces, license plates, house numbers, street signs, or access codes.\n\n"

    private val EMAIL_REGEX = Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b")
    private val PHONE_REGEX = Regex("\\b(?:\\+?1[-.\\s]?)?(?:\\(?\\d{3}\\)?[-.\\s]?)\\d{3}[-.\\s]?\\d{4}\\b")
    private val GATE_CODE_REGEX = Regex("(?i)(gate\\s*code|pin|lockbox|pump\\s*room\\s*code|alarm\\s*code)\\s*[:#=-]?\\s*[#*]?(?:\\d{3,8}|[A-Za-z0-9]{4,8})")
    private val SSN_REGEX = Regex("\\b\\d{3}-\\d{2}-\\d{4}\\b")
    private val CARD_CANDIDATE_REGEX = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
    private val BANK_ACCOUNT_REGEX = Regex("(?i)(routing|account|acct)\\s*(?:number|num|no|#)?\\s*[:#=-]?\\s*\\d{6,17}\\b")
    private val STREET_ADDRESS_REGEX = Regex(
        "(?i)\\b\\d{1,6}\\s+(?:[NSEW]\\.?\\s+)?[A-Za-z0-9.'-]+(?:\\s+[A-Za-z0-9.'-]+){0,3}\\s+" +
            "(?:St|Street|Ave|Avenue|Rd|Road|Dr|Drive|Ln|Lane|Blvd|Boulevard|Ct|Court|Cir|Circle|Way|Pl|Place|Pkwy|Parkway|Trl|Trail|Ter|Terrace)\\b\\.?"
    )

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    private val providers = ConcurrentHashMap<String, AiProvider>().apply {
        val defaultProvider = FirebaseAiLogicProvider()
        put(defaultProvider.providerId, defaultProvider)
    }

    private data class InFlightQuotaReservation(
        val dayKey: String,
        val monthKey: String,
        val reservedSpendUsd: Double
    )

    private val usageLock = Any()
    private var appContext: Context? = null
    private val usageLogs = mutableListOf<AiGatewayUsageEntry>()
    private var cumulativeCounters = AiCumulativeCounters()
    private var inFlightCalls: Int = 0
    private var inFlightReservedSpendUsd: Double = 0.0

    /**
     * Optional hook installed by [com.example.data.repository.PoolRepository] to mirror
     * per-tenant policy and cumulative usage counters to Firestore across company devices.
     */
    @Volatile
    var onCloudSyncRequested: ((tenantId: String) -> Unit)? = null

    private val _policy = MutableStateFlow(AiGatewayPolicyConfig())
    val policy: StateFlow<AiGatewayPolicyConfig> = _policy.asStateFlow()

    private val _usageSummary = MutableStateFlow(AiGatewayUsageSummary())
    val usageSummary: StateFlow<AiGatewayUsageSummary> = _usageSummary.asStateFlow()

    fun registerProvider(provider: AiProvider) {
        providers[provider.providerId] = provider
    }

    fun registeredProviders(): List<AiProvider> = providers.values.toList()

    fun activeProvider(providerId: String = _policy.value.activeProviderId): AiProvider? =
        providers[providerId] ?: providers.values.firstOrNull()

    fun supportedModelsForActiveProvider(providerId: String = _policy.value.activeProviderId): List<String> {
        val provider = activeProvider(providerId) ?: return SUPPORTED_MODELS
        return provider.supportedModels.toList().sorted()
    }

    fun validateModelForProvider(provider: AiProvider, modelName: String): Boolean =
        modelName.isNotBlank() && modelName in provider.supportedModels

    fun initialize(context: Context, tenantId: String) {
        appContext = context.applicationContext
        loadPolicyAndUsage(context.applicationContext, tenantId)
    }

    fun updatePolicy(context: Context, updated: AiGatewayPolicyConfig, triggerCloudSync: Boolean = true) {
        appContext = context.applicationContext
        val provider = activeProvider(updated.activeProviderId)
        val validatedRoutes = AiTaskType.entries.associateWith { task ->
            val requested = updated.taskRoutes[task]
                ?: AiModelRouteConfig(task, task.defaultPrimaryModel, task.defaultFallbackModel)
            val safePrimary = if (provider != null && validateModelForProvider(provider, requested.primaryModel)) {
                requested.primaryModel
            } else {
                provider?.supportedModels?.firstOrNull { it == task.defaultPrimaryModel }
                    ?: provider?.supportedModels?.firstOrNull()
                    ?: task.defaultPrimaryModel
            }
            val safeFallback = if (provider != null && validateModelForProvider(provider, requested.fallbackModel)) {
                requested.fallbackModel
            } else {
                provider?.supportedModels?.firstOrNull { it == task.defaultFallbackModel }
                    ?: provider?.supportedModels?.firstOrNull { it != safePrimary }
                    ?: safePrimary
            }
            AiModelRouteConfig(task, safePrimary, safeFallback)
        }
        val sanitized = updated.copy(
            activeProviderId = provider?.providerId ?: "firebase_ai_logic",
            dailyCallLimit = updated.dailyCallLimit.coerceIn(5, 5000),
            monthlySpendLimitUsd = updated.monthlySpendLimitUsd.coerceIn(1.0, 1000.0),
            taskRoutes = validatedRoutes
        )
        _policy.value = sanitized
        savePolicy(context.applicationContext, sanitized)
        emitUsageSummary()
        if (triggerCloudSync) {
            onCloudSyncRequested?.invoke(sanitized.tenantId)
        }
    }

    fun updateTaskModelRoute(
        context: Context,
        taskType: AiTaskType,
        primaryModel: String,
        fallbackModel: String
    ): Result<AiModelRouteConfig> {
        val current = _policy.value
        val provider = activeProvider(current.activeProviderId)
            ?: return Result.failure(IllegalStateException("No active AI provider registered."))
        if (!validateModelForProvider(provider, primaryModel)) {
            return Result.failure(
                IllegalArgumentException(
                    "Model '$primaryModel' is not supported by ${provider.displayName}. Allowed: ${provider.supportedModels.joinToString()}"
                )
            )
        }
        if (!validateModelForProvider(provider, fallbackModel)) {
            return Result.failure(
                IllegalArgumentException(
                    "Fallback model '$fallbackModel' is not supported by ${provider.displayName}. Allowed: ${provider.supportedModels.joinToString()}"
                )
            )
        }
        val route = AiModelRouteConfig(taskType, primaryModel, fallbackModel)
        val updatedRoutes = current.taskRoutes.toMutableMap()
        updatedRoutes[taskType] = route
        updatePolicy(context, current.copy(taskRoutes = updatedRoutes))
        return Result.success(route)
    }

    /**
     * Scrubs customer PII (emails, phone numbers, gate/lockbox/alarm codes, SSNs,
     * payment card numbers, bank/routing numbers, street addresses, and any caller-supplied
     * customer identifiers) from prompts prior to outbound AI inference.
     */
    fun redactCustomerPii(
        rawPrompt: String,
        knownSensitiveTerms: List<String> = emptyList()
    ): Pair<String, Int> {
        var count = 0
        var scrubbed = EMAIL_REGEX.replace(rawPrompt) {
            count++
            "[REDACTED_EMAIL]"
        }
        scrubbed = SSN_REGEX.replace(scrubbed) {
            count++
            "[REDACTED_SSN]"
        }
        scrubbed = BANK_ACCOUNT_REGEX.replace(scrubbed) { match ->
            count++
            val label = match.groupValues.getOrNull(1).orEmpty().ifBlank { "Account" }
            "$label: [REDACTED_ACCOUNT]"
        }
        scrubbed = CARD_CANDIDATE_REGEX.replace(scrubbed) { match ->
            val digitsOnly = match.value.filter { it.isDigit() }
            if (digitsOnly.length in 13..19 && passesLuhnCheck(digitsOnly)) {
                count++
                "[REDACTED_CARD]"
            } else {
                match.value
            }
        }
        scrubbed = PHONE_REGEX.replace(scrubbed) {
            count++
            "[REDACTED_PHONE]"
        }
        scrubbed = GATE_CODE_REGEX.replace(scrubbed) { match ->
            count++
            val prefix = match.groupValues.getOrNull(1).orEmpty().ifBlank { "Access Code" }
            "$prefix: [REDACTED_ACCESS_CODE]"
        }
        scrubbed = STREET_ADDRESS_REGEX.replace(scrubbed) {
            count++
            "[REDACTED_ADDRESS]"
        }
        knownSensitiveTerms
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinctBy { it.lowercase(Locale.US) }
            .forEach { term ->
                val regex = Regex("(?i)\\b${Regex.escape(term)}\\b")
                scrubbed = regex.replace(scrubbed) {
                    count++
                    "[REDACTED_CUSTOMER]"
                }
            }
        return scrubbed to count
    }

    private fun passesLuhnCheck(digits: String): Boolean {
        var sum = 0
        var doubleNext = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (doubleNext) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleNext = !doubleNext
        }
        return sum % 10 == 0
    }

    fun applyPhotoPrivacyGuardrail(promptText: String, hasImage: Boolean): Pair<String, Boolean> {
        if (!hasImage) return promptText to false
        return (PHOTO_PRIVACY_GUARDRAIL_PREFIX + promptText) to true
    }

    /**
     * Computes USD cost from actual provider token usage when available, falling back to
     * deterministic per-task cost estimate if the provider omits token metadata.
     */
    fun calculateCostUsd(
        modelName: String,
        taskType: AiTaskType,
        inputTokens: Int?,
        outputTokens: Int?
    ): Pair<Double, Boolean> {
        if (inputTokens != null || outputTokens != null) {
            val rates = MODEL_TOKEN_RATES[modelName]
                ?: ModelTokenRates(inputPerMillionUsd = 0.50, outputPerMillionUsd = 3.00)
            val inCost = (inputTokens ?: 0).coerceAtLeast(0) / 1_000_000.0 * rates.inputPerMillionUsd
            val outCost = (outputTokens ?: 0).coerceAtLeast(0) / 1_000_000.0 * rates.outputPerMillionUsd
            return (inCost + outCost) to true
        }
        return taskType.estimatedCostPerCallUsd to false
    }

    /**
     * Validates structured JSON output against required keys before returning to callers.
     */
    fun validateStructuredJson(rawJson: String, requiredFields: List<String>): Result<JSONObject> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
                "AI response was not a valid JSON object."
            }
            val obj = JSONObject(trimmed)
            val missing = requiredFields.filter { field -> !obj.has(field) }
            require(missing.isEmpty()) {
                "Structured AI response missing required fields: ${missing.joinToString(", ")}"
            }
            obj
        }
    }

    fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    /**
     * Executes an AI request through the active [AiProvider] with feature-flag check,
     * exact cumulative quota/budget enforcement, provider model validation, PII redaction,
     * photo privacy guardrail, split-timeout failover, actual token tracking, JSON validation,
     * and persistent cumulative + activity log storage.
     */
    suspend fun execute(
        request: AiGatewayRequest,
        providerOverride: AiProvider? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<AiGatewayResponse> {
        if (!FeatureFlagRegistry.isEnabled(PlatformFeatureFlag.MODULE_E_CENTRAL_AI_GATEWAY)) {
            return Result.failure(
                IllegalStateException("Central AI Gateway is currently disabled by administrator feature flag.")
            )
        }

        val currentPolicy = _policy.value
        val provider = providerOverride
            ?: providers[currentPolicy.activeProviderId]
            ?: providers.values.firstOrNull()
            ?: return Result.failure(IllegalStateException("No AI provider registered in Central AI Gateway."))

        val route = currentPolicy.taskRoutes[request.taskType]
            ?: AiModelRouteConfig(
                request.taskType,
                request.taskType.defaultPrimaryModel,
                request.taskType.defaultFallbackModel
            )

        if (!validateModelForProvider(provider, route.primaryModel)) {
            return Result.failure(
                IllegalArgumentException(
                    "Configured primary model '${route.primaryModel}' is not supported by ${provider.displayName}. Supported: ${provider.supportedModels.joinToString()}"
                )
            )
        }
        val canUseFallback = route.fallbackModel != route.primaryModel &&
            validateModelForProvider(provider, route.fallbackModel)

        val reservationCost = request.taskType.estimatedCostPerCallUsd.coerceAtLeast(0.0)
        var quotaRejectionMessage: String? = null
        val reservation: InFlightQuotaReservation? = synchronized(usageLock) {
            cumulativeCounters = rolloverCountersIfNeeded(cumulativeCounters, nowMillis)
            val projectedCalls = cumulativeCounters.todayCalls + inFlightCalls
            val projectedSpend = cumulativeCounters.monthSpendUsd + inFlightReservedSpendUsd
            when {
                projectedCalls >= currentPolicy.dailyCallLimit -> {
                    quotaRejectionMessage = "Daily AI request cap reached ($projectedCalls/${currentPolicy.dailyCallLimit}). Adjust limits in Executive Hub > AI & Flags."
                    null
                }
                projectedSpend >= currentPolicy.monthlySpendLimitUsd -> {
                    quotaRejectionMessage = "Monthly AI spending cap reached ($${String.format(Locale.US, "%.2f", projectedSpend)} / $${String.format(Locale.US, "%.2f", currentPolicy.monthlySpendLimitUsd)})."
                    null
                }
                else -> {
                    inFlightCalls += 1
                    inFlightReservedSpendUsd += reservationCost
                    InFlightQuotaReservation(
                        dayKey = cumulativeCounters.dayKey,
                        monthKey = cumulativeCounters.monthKey,
                        reservedSpendUsd = reservationCost
                    )
                }
            }
        }
        if (reservation == null) {
            emitUsageSummary(nowMillis)
            return Result.failure(
                IllegalStateException(quotaRejectionMessage ?: "AI quota limit reached.")
            )
        }

        val (scrubbedPrompt, redactions) = if (currentPolicy.redactCustomerPii) {
            redactCustomerPii(request.promptText, request.sensitiveTermsToRedact)
        } else {
            request.promptText to 0
        }
        val (effectivePrompt, photoPrivacyApplied) = if (currentPolicy.enforcePhotoPiiGuardrail) {
            applyPhotoPrivacyGuardrail(scrubbedPrompt, request.imageBitmap != null)
        } else {
            scrubbedPrompt to false
        }

        var reservationCommitted = false
        return try {

        val startMs = System.currentTimeMillis()
        var modelUsed = route.primaryModel
        var usedFallback = false

        val providerResult: Result<AiProviderResult> = try {
            val rawResult = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    provider.generate(
                        modelName = route.primaryModel,
                        promptText = effectivePrompt,
                        imageBitmap = request.imageBitmap,
                        responseSchema = request.responseSchema,
                        maxOutputTokens = request.maxOutputTokens
                    )
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (!canUseFallback) throw e
                Log.w(AI_GW_TAG, "Primary model ${route.primaryModel} timed out; falling back to ${route.fallbackModel}", e)
                usedFallback = true
                modelUsed = route.fallbackModel
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    provider.generate(
                        modelName = route.fallbackModel,
                        promptText = effectivePrompt,
                        imageBitmap = request.imageBitmap,
                        responseSchema = request.responseSchema,
                        maxOutputTokens = request.maxOutputTokens
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e) || !canUseFallback) {
                    throw e
                }
                Log.w(AI_GW_TAG, "Primary model ${route.primaryModel} hit transient failure; falling back to ${route.fallbackModel}", e)
                usedFallback = true
                modelUsed = route.fallbackModel
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    provider.generate(
                        modelName = route.fallbackModel,
                        promptText = effectivePrompt,
                        imageBitmap = request.imageBitmap,
                        responseSchema = request.responseSchema,
                        maxOutputTokens = request.maxOutputTokens
                    )
                }
            }

            if (rawResult.text.isBlank()) {
                throw IllegalStateException("AI model returned an empty response.")
            }

            if (request.requiredJsonFields.isNotEmpty() || request.responseSchema != null) {
                validateStructuredJson(rawResult.text, request.requiredJsonFields).getOrThrow()
            }

            Result.success(rawResult)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Result.failure(IllegalStateException("AI request timed out across primary and fallback models. Please retry."))
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.e(AI_GW_TAG, "AI Gateway call failed for ${request.taskType}", e)
            Result.failure(e)
        }

        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val okPayload = providerResult.getOrNull()
        val (costUsd, usedActualTokens) = if (okPayload != null) {
            calculateCostUsd(modelUsed, request.taskType, okPayload.inputTokens, okPayload.outputTokens)
        } else {
            0.0 to false
        }

        recordUsage(
            entry = AiGatewayUsageEntry(
                timestampMillis = nowMillis,
                taskType = request.taskType,
                providerId = provider.providerId,
                modelUsed = modelUsed,
                usedFallback = usedFallback,
                succeeded = providerResult.isSuccess,
                piiRedactionsCount = redactions,
                estimatedCostUsd = costUsd,
                latencyMs = latencyMs,
                errorSummary = providerResult.exceptionOrNull()?.message.orEmpty().take(140),
                inputTokens = okPayload?.inputTokens,
                outputTokens = okPayload?.outputTokens,
                totalTokens = okPayload?.totalTokens,
                usedActualTokenMetrics = usedActualTokens,
                photoPrivacyApplied = photoPrivacyApplied
            ),
            nowMillis = nowMillis,
            reservation = reservation
        )
        reservationCommitted = true

        providerResult.map { payload ->
            AiGatewayResponse(
                text = payload.text,
                providerId = provider.providerId,
                modelUsed = modelUsed,
                usedFallback = usedFallback,
                piiRedactionsCount = redactions,
                estimatedCostUsd = costUsd,
                latencyMs = latencyMs,
                inputTokens = payload.inputTokens,
                outputTokens = payload.outputTokens,
                totalTokens = payload.totalTokens,
                usedActualTokenMetrics = usedActualTokens,
                photoPrivacyApplied = photoPrivacyApplied
            )
        }
        } finally {
            if (!reservationCommitted) {
                releaseInFlightReservation(reservation)
            }
        }
    }

    /**
     * Exports policy settings for company-wide Firestore sync (strictly zero API secrets).
     */
    fun exportPolicyForCloud(): Map<String, Any> {
        val p = _policy.value
        val routesJson = JSONObject()
        p.taskRoutes.forEach { (task, cfg) ->
            routesJson.put(
                task.name,
                JSONObject().apply {
                    put("primary", cfg.primaryModel)
                    put("fallback", cfg.fallbackModel)
                }
            )
        }
        return mapOf(
            "tenantId" to p.tenantId,
            "activeProviderId" to p.activeProviderId,
            "dailyCallLimit" to p.dailyCallLimit,
            "monthlySpendLimitUsd" to p.monthlySpendLimitUsd,
            "redactCustomerPii" to p.redactCustomerPii,
            "enforcePhotoPiiGuardrail" to p.enforcePhotoPiiGuardrail,
            "enforceDeterministicFinancialAndChemGuardrail" to p.enforceDeterministicFinancialAndChemGuardrail,
            "routesJson" to routesJson.toString(),
            "lastModified" to System.currentTimeMillis()
        )
    }

    /**
     * Exports cumulative usage counters for company-wide Firestore sync so multi-device usage
     * stays consistent against daily and monthly caps.
     */
    fun exportCumulativeCountersForCloud(nowMillis: Long = System.currentTimeMillis()): Map<String, Any> {
        val c = synchronized(usageLock) {
            cumulativeCounters = rolloverCountersIfNeeded(cumulativeCounters, nowMillis)
            cumulativeCounters
        }
        return mapOf(
            "tenantId" to _policy.value.tenantId,
            "dayKey" to c.dayKey,
            "todayCalls" to c.todayCalls,
            "todayInputTokens" to c.todayInputTokens,
            "todayOutputTokens" to c.todayOutputTokens,
            "monthKey" to c.monthKey,
            "monthCalls" to c.monthCalls,
            "monthSpendUsd" to c.monthSpendUsd,
            "monthInputTokens" to c.monthInputTokens,
            "monthOutputTokens" to c.monthOutputTokens,
            "actualTokenTrackedCalls" to c.actualTokenTrackedCalls,
            "fallbackCount" to c.fallbackCount,
            "failureCount" to c.failureCount,
            "totalPiiRedactions" to c.totalPiiRedactions,
            "photoPrivacyGuardrailCount" to c.photoPrivacyGuardrailCount,
            "lastUpdatedMillis" to nowMillis
        )
    }

    /**
     * Merges company-wide policy and cumulative usage fetched from Firestore into local state.
     * For cumulative counters on matching day/month keys, takes the higher count so concurrent
     * usage from multiple company devices never regresses below actual consumption.
     */
    fun mergeCloudPolicyAndUsage(
        context: Context,
        tenantId: String,
        policyData: Map<String, Any>?,
        usageData: Map<String, Any>?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        appContext = context.applicationContext
        if (policyData != null && policyData.isNotEmpty()) {
            val current = _policy.value
            val routes = current.taskRoutes.toMutableMap()
            val rawRoutes = policyData["routesJson"] as? String
            if (!rawRoutes.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(rawRoutes)
                    AiTaskType.entries.forEach { task ->
                        val r = obj.optJSONObject(task.name) ?: return@forEach
                        val p = r.optString("primary", task.defaultPrimaryModel)
                        val f = r.optString("fallback", task.defaultFallbackModel)
                        routes[task] = AiModelRouteConfig(task, p, f)
                    }
                }
            }
            val mergedPolicy = current.copy(
                tenantId = tenantId,
                activeProviderId = (policyData["activeProviderId"] as? String)?.ifBlank { current.activeProviderId }
                    ?: current.activeProviderId,
                dailyCallLimit = ((policyData["dailyCallLimit"] as? Number)?.toInt() ?: current.dailyCallLimit)
                    .coerceIn(5, 5000),
                monthlySpendLimitUsd = ((policyData["monthlySpendLimitUsd"] as? Number)?.toDouble()
                    ?: current.monthlySpendLimitUsd).coerceIn(1.0, 1000.0),
                redactCustomerPii = (policyData["redactCustomerPii"] as? Boolean) ?: current.redactCustomerPii,
                enforcePhotoPiiGuardrail = (policyData["enforcePhotoPiiGuardrail"] as? Boolean)
                    ?: current.enforcePhotoPiiGuardrail,
                enforceDeterministicFinancialAndChemGuardrail =
                    (policyData["enforceDeterministicFinancialAndChemGuardrail"] as? Boolean)
                        ?: current.enforceDeterministicFinancialAndChemGuardrail,
                lastSyncedMillis = nowMillis,
                taskRoutes = routes
            )
            updatePolicy(context, mergedPolicy, triggerCloudSync = false)
        }

        if (usageData != null && usageData.isNotEmpty()) {
            val todayKey = AiCumulativeCounters.currentDayKey(nowMillis)
            val monthKey = AiCumulativeCounters.currentMonthKey(nowMillis)
            val remoteDayKey = usageData["dayKey"] as? String ?: ""
            val remoteMonthKey = usageData["monthKey"] as? String ?: ""
            synchronized(usageLock) {
                val local = rolloverCountersIfNeeded(cumulativeCounters, nowMillis)
                val mergedTodayCalls = if (remoteDayKey == todayKey) {
                    max(local.todayCalls, (usageData["todayCalls"] as? Number)?.toInt() ?: 0)
                } else local.todayCalls
                val mergedTodayIn = if (remoteDayKey == todayKey) {
                    max(local.todayInputTokens, (usageData["todayInputTokens"] as? Number)?.toLong() ?: 0L)
                } else local.todayInputTokens
                val mergedTodayOut = if (remoteDayKey == todayKey) {
                    max(local.todayOutputTokens, (usageData["todayOutputTokens"] as? Number)?.toLong() ?: 0L)
                } else local.todayOutputTokens

                val mergedMonthCalls = if (remoteMonthKey == monthKey) {
                    max(local.monthCalls, (usageData["monthCalls"] as? Number)?.toInt() ?: 0)
                } else local.monthCalls
                val mergedMonthSpend = if (remoteMonthKey == monthKey) {
                    max(local.monthSpendUsd, (usageData["monthSpendUsd"] as? Number)?.toDouble() ?: 0.0)
                } else local.monthSpendUsd
                val mergedMonthIn = if (remoteMonthKey == monthKey) {
                    max(local.monthInputTokens, (usageData["monthInputTokens"] as? Number)?.toLong() ?: 0L)
                } else local.monthInputTokens
                val mergedMonthOut = if (remoteMonthKey == monthKey) {
                    max(local.monthOutputTokens, (usageData["monthOutputTokens"] as? Number)?.toLong() ?: 0L)
                } else local.monthOutputTokens
                val mergedActualTracked = if (remoteMonthKey == monthKey) {
                    max(local.actualTokenTrackedCalls, (usageData["actualTokenTrackedCalls"] as? Number)?.toInt() ?: 0)
                } else local.actualTokenTrackedCalls
                val mergedFallbacks = if (remoteMonthKey == monthKey) {
                    max(local.fallbackCount, (usageData["fallbackCount"] as? Number)?.toInt() ?: 0)
                } else local.fallbackCount
                val mergedFailures = if (remoteMonthKey == monthKey) {
                    max(local.failureCount, (usageData["failureCount"] as? Number)?.toInt() ?: 0)
                } else local.failureCount
                val mergedPii = if (remoteMonthKey == monthKey) {
                    max(local.totalPiiRedactions, (usageData["totalPiiRedactions"] as? Number)?.toInt() ?: 0)
                } else local.totalPiiRedactions
                val mergedPhotoGuard = if (remoteMonthKey == monthKey) {
                    max(local.photoPrivacyGuardrailCount, (usageData["photoPrivacyGuardrailCount"] as? Number)?.toInt() ?: 0)
                } else local.photoPrivacyGuardrailCount

                cumulativeCounters = local.copy(
                    dayKey = todayKey,
                    todayCalls = mergedTodayCalls,
                    todayInputTokens = mergedTodayIn,
                    todayOutputTokens = mergedTodayOut,
                    monthKey = monthKey,
                    monthCalls = mergedMonthCalls,
                    monthSpendUsd = mergedMonthSpend,
                    monthInputTokens = mergedMonthIn,
                    monthOutputTokens = mergedMonthOut,
                    actualTokenTrackedCalls = mergedActualTracked,
                    fallbackCount = mergedFallbacks,
                    failureCount = mergedFailures,
                    totalPiiRedactions = mergedPii,
                    photoPrivacyGuardrailCount = mergedPhotoGuard,
                    lastUpdatedMillis = nowMillis
                )
            }
            saveCumulativeCounters(context.applicationContext, tenantId)
            emitUsageSummary(nowMillis)
        }
    }

    internal fun resetUsageForTesting(policyOverride: AiGatewayPolicyConfig = AiGatewayPolicyConfig()) {
        synchronized(usageLock) {
            usageLogs.clear()
            cumulativeCounters = AiCumulativeCounters()
            inFlightCalls = 0
            inFlightReservedSpendUsd = 0.0
        }
        appContext = null
        onCloudSyncRequested = null
        _policy.value = policyOverride
        emitUsageSummary()
    }

    internal fun storedRecentLogCountForTesting(): Int = synchronized(usageLock) { usageLogs.size }

    internal fun inFlightReservationCountForTesting(): Int = synchronized(usageLock) { inFlightCalls }

    private fun releaseInFlightReservation(reservation: InFlightQuotaReservation) {
        synchronized(usageLock) {
            inFlightCalls = (inFlightCalls - 1).coerceAtLeast(0)
            inFlightReservedSpendUsd = (inFlightReservedSpendUsd - reservation.reservedSpendUsd).coerceAtLeast(0.0)
        }
    }

    private fun rolloverCountersIfNeeded(
        counters: AiCumulativeCounters,
        nowMillis: Long
    ): AiCumulativeCounters {
        val todayKey = AiCumulativeCounters.currentDayKey(nowMillis)
        val monthKey = AiCumulativeCounters.currentMonthKey(nowMillis)
        var updated = counters
        if (updated.dayKey != todayKey) {
            updated = updated.copy(
                dayKey = todayKey,
                todayCalls = 0,
                todayInputTokens = 0L,
                todayOutputTokens = 0L
            )
        }
        if (updated.monthKey != monthKey) {
            updated = updated.copy(
                monthKey = monthKey,
                monthCalls = 0,
                monthSpendUsd = 0.0,
                monthInputTokens = 0L,
                monthOutputTokens = 0L,
                actualTokenTrackedCalls = 0,
                fallbackCount = 0,
                failureCount = 0,
                totalPiiRedactions = 0,
                photoPrivacyGuardrailCount = 0
            )
        }
        return updated
    }

    private fun recordUsage(
        entry: AiGatewayUsageEntry,
        nowMillis: Long,
        reservation: InFlightQuotaReservation? = null
    ) {
        synchronized(usageLock) {
            if (reservation != null) {
                inFlightCalls = (inFlightCalls - 1).coerceAtLeast(0)
                inFlightReservedSpendUsd = (inFlightReservedSpendUsd - reservation.reservedSpendUsd).coerceAtLeast(0.0)
            }
            // 1. Update rolling display log (strictly capped at MAX_STORED_LOGS = 40)
            usageLogs.add(0, entry)
            while (usageLogs.size > MAX_STORED_LOGS) {
                usageLogs.removeAt(usageLogs.lastIndex)
            }

            // 2. Atomically increment cumulative daily/monthly counters independent of log retention
            val rolled = rolloverCountersIfNeeded(cumulativeCounters, nowMillis)
            val inTokens = (entry.inputTokens ?: 0).coerceAtLeast(0).toLong()
            val outTokens = (entry.outputTokens ?: 0).coerceAtLeast(0).toLong()
            cumulativeCounters = rolled.copy(
                todayCalls = rolled.todayCalls + 1,
                todayInputTokens = rolled.todayInputTokens + inTokens,
                todayOutputTokens = rolled.todayOutputTokens + outTokens,
                monthCalls = rolled.monthCalls + 1,
                monthSpendUsd = rolled.monthSpendUsd + entry.estimatedCostUsd,
                monthInputTokens = rolled.monthInputTokens + inTokens,
                monthOutputTokens = rolled.monthOutputTokens + outTokens,
                actualTokenTrackedCalls = rolled.actualTokenTrackedCalls + if (entry.usedActualTokenMetrics) 1 else 0,
                fallbackCount = rolled.fallbackCount + if (entry.usedFallback) 1 else 0,
                failureCount = rolled.failureCount + if (!entry.succeeded) 1 else 0,
                totalPiiRedactions = rolled.totalPiiRedactions + entry.piiRedactionsCount,
                photoPrivacyGuardrailCount = rolled.photoPrivacyGuardrailCount + if (entry.photoPrivacyApplied) 1 else 0,
                lastUpdatedMillis = nowMillis
            )
        }
        emitUsageSummary(nowMillis)
        val tenantId = _policy.value.tenantId
        appContext?.let { ctx ->
            saveCumulativeCounters(ctx, tenantId)
            saveUsageLogs(ctx, tenantId)
        }
        onCloudSyncRequested?.invoke(tenantId)
    }

    private fun emitUsageSummary(nowMillis: Long = System.currentTimeMillis()) {
        val currentPolicy = _policy.value
        val (countersSnapshot, recentSnapshot) = synchronized(usageLock) {
            cumulativeCounters = rolloverCountersIfNeeded(cumulativeCounters, nowMillis)
            cumulativeCounters to usageLogs.take(15)
        }
        _usageSummary.value = AiGatewayUsageSummary(
            todayCalls = countersSnapshot.todayCalls,
            dailyCallLimit = currentPolicy.dailyCallLimit,
            monthCalls = countersSnapshot.monthCalls,
            monthEstimatedSpendUsd = countersSnapshot.monthSpendUsd,
            monthlySpendLimitUsd = currentPolicy.monthlySpendLimitUsd,
            todayInputTokens = countersSnapshot.todayInputTokens,
            todayOutputTokens = countersSnapshot.todayOutputTokens,
            monthInputTokens = countersSnapshot.monthInputTokens,
            monthOutputTokens = countersSnapshot.monthOutputTokens,
            actualTokenTrackedCalls = countersSnapshot.actualTokenTrackedCalls,
            fallbackCount = countersSnapshot.fallbackCount,
            failureCount = countersSnapshot.failureCount,
            totalPiiRedactions = countersSnapshot.totalPiiRedactions,
            photoPrivacyGuardrailCount = countersSnapshot.photoPrivacyGuardrailCount,
            lastSyncedMillis = max(currentPolicy.lastSyncedMillis, countersSnapshot.lastUpdatedMillis),
            recentLogs = recentSnapshot
        )
    }

    private fun savePolicy(context: Context, policy: AiGatewayPolicyConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val routesJson = JSONObject()
        policy.taskRoutes.forEach { (task, cfg) ->
            routesJson.put(
                task.name,
                JSONObject().apply {
                    put("primary", cfg.primaryModel)
                    put("fallback", cfg.fallbackModel)
                }
            )
        }
        val keyPrefix = policy.tenantId
        prefs.edit()
            .putString("${keyPrefix}_provider", policy.activeProviderId)
            .putInt("${keyPrefix}_daily_limit", policy.dailyCallLimit)
            .putFloat("${keyPrefix}_monthly_spend", policy.monthlySpendLimitUsd.toFloat())
            .putBoolean("${keyPrefix}_redact_pii", policy.redactCustomerPii)
            .putBoolean("${keyPrefix}_photo_pii_guard", policy.enforcePhotoPiiGuardrail)
            .putBoolean("${keyPrefix}_deterministic_guard", policy.enforceDeterministicFinancialAndChemGuardrail)
            .putLong("${keyPrefix}_last_synced", policy.lastSyncedMillis)
            .putString("${keyPrefix}_routes", routesJson.toString())
            .apply()
    }

    private fun saveCumulativeCounters(context: Context, tenantId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val c = synchronized(usageLock) { cumulativeCounters }
        val json = JSONObject().apply {
            put("dayKey", c.dayKey)
            put("todayCalls", c.todayCalls)
            put("todayInputTokens", c.todayInputTokens)
            put("todayOutputTokens", c.todayOutputTokens)
            put("monthKey", c.monthKey)
            put("monthCalls", c.monthCalls)
            put("monthSpendUsd", c.monthSpendUsd)
            put("monthInputTokens", c.monthInputTokens)
            put("monthOutputTokens", c.monthOutputTokens)
            put("actualTokenTrackedCalls", c.actualTokenTrackedCalls)
            put("fallbackCount", c.fallbackCount)
            put("failureCount", c.failureCount)
            put("totalPiiRedactions", c.totalPiiRedactions)
            put("photoPrivacyGuardrailCount", c.photoPrivacyGuardrailCount)
            put("lastUpdatedMillis", c.lastUpdatedMillis)
        }
        prefs.edit().putString("${tenantId}_cumulative_counters", json.toString()).apply()
    }

    private fun saveUsageLogs(context: Context, tenantId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        val snapshot = synchronized(usageLock) { usageLogs.toList() }
        snapshot.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("ts", entry.timestampMillis)
                    put("task", entry.taskType.name)
                    put("provider", entry.providerId)
                    put("model", entry.modelUsed)
                    put("fallback", entry.usedFallback)
                    put("ok", entry.succeeded)
                    put("pii", entry.piiRedactionsCount)
                    put("cost", entry.estimatedCostUsd)
                    put("lat", entry.latencyMs)
                    put("err", entry.errorSummary)
                    if (entry.inputTokens != null) put("inTok", entry.inputTokens)
                    if (entry.outputTokens != null) put("outTok", entry.outputTokens)
                    if (entry.totalTokens != null) put("totTok", entry.totalTokens)
                    put("actTok", entry.usedActualTokenMetrics)
                    put("photoPii", entry.photoPrivacyApplied)
                }
            )
        }
        prefs.edit().putString("${tenantId}_usage_logs", arr.toString()).apply()
    }

    private fun loadPolicyAndUsage(context: Context, tenantId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activeProviderId = prefs.getString("${tenantId}_provider", "firebase_ai_logic")
            .orEmpty().ifBlank { "firebase_ai_logic" }
        val provider = activeProvider(activeProviderId)
        val routes = AiTaskType.entries.associateWith { task ->
            AiModelRouteConfig(task, task.defaultPrimaryModel, task.defaultFallbackModel)
        }.toMutableMap()
        runCatching {
            val rawRoutes = prefs.getString("${tenantId}_routes", null)
            if (!rawRoutes.isNullOrBlank()) {
                val obj = JSONObject(rawRoutes)
                AiTaskType.entries.forEach { task ->
                    val r = obj.optJSONObject(task.name)
                    if (r != null) {
                        val p = r.optString("primary", task.defaultPrimaryModel)
                        val f = r.optString("fallback", task.defaultFallbackModel)
                        routes[task] = AiModelRouteConfig(
                            taskType = task,
                            primaryModel = if (provider != null && validateModelForProvider(provider, p)) p else task.defaultPrimaryModel,
                            fallbackModel = if (provider != null && validateModelForProvider(provider, f)) f else task.defaultFallbackModel
                        )
                    }
                }
            }
        }
        _policy.value = AiGatewayPolicyConfig(
            tenantId = tenantId,
            activeProviderId = provider?.providerId ?: "firebase_ai_logic",
            dailyCallLimit = prefs.getInt("${tenantId}_daily_limit", 150).coerceIn(5, 5000),
            monthlySpendLimitUsd = prefs.getFloat("${tenantId}_monthly_spend", 25.0f).toDouble().coerceIn(1.0, 1000.0),
            redactCustomerPii = prefs.getBoolean("${tenantId}_redact_pii", true),
            enforcePhotoPiiGuardrail = prefs.getBoolean("${tenantId}_photo_pii_guard", true),
            enforceDeterministicFinancialAndChemGuardrail = prefs.getBoolean("${tenantId}_deterministic_guard", true),
            lastSyncedMillis = prefs.getLong("${tenantId}_last_synced", 0L),
            taskRoutes = routes
        )

        val loadedLogs = mutableListOf<AiGatewayUsageEntry>()
        runCatching {
            val rawLogs = prefs.getString("${tenantId}_usage_logs", null)
            if (!rawLogs.isNullOrBlank()) {
                val arr = JSONArray(rawLogs)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val task = runCatching { AiTaskType.valueOf(o.optString("task")) }
                        .getOrDefault(AiTaskType.GENERAL_CHAT)
                    loadedLogs += AiGatewayUsageEntry(
                        timestampMillis = o.optLong("ts", 0L),
                        taskType = task,
                        providerId = o.optString("provider", "firebase_ai_logic"),
                        modelUsed = o.optString("model", MODEL_GEMINI_4_HYDROGEN),
                        usedFallback = o.optBoolean("fallback", false),
                        succeeded = o.optBoolean("ok", true),
                        piiRedactionsCount = o.optInt("pii", 0),
                        estimatedCostUsd = o.optDouble("cost", 0.0),
                        latencyMs = o.optLong("lat", 0L),
                        errorSummary = o.optString("err", ""),
                        inputTokens = if (o.has("inTok")) o.optInt("inTok") else null,
                        outputTokens = if (o.has("outTok")) o.optInt("outTok") else null,
                        totalTokens = if (o.has("totTok")) o.optInt("totTok") else null,
                        usedActualTokenMetrics = o.optBoolean("actTok", false),
                        photoPrivacyApplied = o.optBoolean("photoPii", false)
                    )
                }
            }
        }

        val nowMillis = System.currentTimeMillis()
        val rawCounters = prefs.getString("${tenantId}_cumulative_counters", null)
        val loadedCounters = if (!rawCounters.isNullOrBlank()) {
            runCatching {
                val o = JSONObject(rawCounters)
                rolloverCountersIfNeeded(
                    AiCumulativeCounters(
                        dayKey = o.optString("dayKey", AiCumulativeCounters.currentDayKey(nowMillis)),
                        todayCalls = o.optInt("todayCalls", 0),
                        todayInputTokens = o.optLong("todayInputTokens", 0L),
                        todayOutputTokens = o.optLong("todayOutputTokens", 0L),
                        monthKey = o.optString("monthKey", AiCumulativeCounters.currentMonthKey(nowMillis)),
                        monthCalls = o.optInt("monthCalls", 0),
                        monthSpendUsd = o.optDouble("monthSpendUsd", 0.0),
                        monthInputTokens = o.optLong("monthInputTokens", 0L),
                        monthOutputTokens = o.optLong("monthOutputTokens", 0L),
                        actualTokenTrackedCalls = o.optInt("actualTokenTrackedCalls", 0),
                        fallbackCount = o.optInt("fallbackCount", 0),
                        failureCount = o.optInt("failureCount", 0),
                        totalPiiRedactions = o.optInt("totalPiiRedactions", 0),
                        photoPrivacyGuardrailCount = o.optInt("photoPrivacyGuardrailCount", 0),
                        lastUpdatedMillis = o.optLong("lastUpdatedMillis", 0L)
                    ),
                    nowMillis
                )
            }.getOrDefault(AiCumulativeCounters())
        } else {
            // One-time migration from legacy usage_logs if upgrading from older build
            seedCountersFromLegacyLogs(loadedLogs, nowMillis)
        }

        synchronized(usageLock) {
            usageLogs.clear()
            usageLogs.addAll(loadedLogs.take(MAX_STORED_LOGS))
            cumulativeCounters = loadedCounters
            inFlightCalls = 0
            inFlightReservedSpendUsd = 0.0
        }
        if (rawCounters.isNullOrBlank() && loadedLogs.isNotEmpty()) {
            saveCumulativeCounters(context, tenantId)
        }
        emitUsageSummary()
    }

    private fun seedCountersFromLegacyLogs(
        logs: List<AiGatewayUsageEntry>,
        nowMillis: Long
    ): AiCumulativeCounters {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val todayKey = dayFmt.format(Date(nowMillis))
        val monthKey = monthFmt.format(Date(nowMillis))
        var todayCalls = 0
        var monthCalls = 0
        var monthSpend = 0.0
        var fallbacks = 0
        var failures = 0
        var pii = 0
        logs.forEach { log ->
            val d = Date(log.timestampMillis)
            if (dayFmt.format(d) == todayKey) todayCalls++
            if (monthFmt.format(d) == monthKey) {
                monthCalls++
                monthSpend += log.estimatedCostUsd
                if (log.usedFallback) fallbacks++
                if (!log.succeeded) failures++
                pii += log.piiRedactionsCount
            }
        }
        return AiCumulativeCounters(
            dayKey = todayKey,
            todayCalls = todayCalls,
            monthKey = monthKey,
            monthCalls = monthCalls,
            monthSpendUsd = monthSpend,
            fallbackCount = fallbacks,
            failureCount = failures,
            totalPiiRedactions = pii,
            lastUpdatedMillis = nowMillis
        )
    }
}
