package com.example.util

import com.example.data.model.SubscriptionStatus
import com.example.data.model.SubscriptionTier
import com.example.data.model.TenantConstants
import com.example.data.model.TenantLimits
import com.example.data.model.TenantProfile

/**
 * Feature actions evaluated against a company's subscription tier, status, and resource caps.
 */
enum class EntitlementAction {
    ADD_CUSTOMER,
    ADD_TECHNICIAN,
    MANAGE_COMMERCIAL_POOLS,
    SEND_DIRECT_EMAIL,
    USE_GEMINI_AI,
    SUBMIT_FIELD_SERVICE_REPORT,
    EXPORT_TENANT_DATA
}

/**
 * Pure result returned by [SubscriptionEntitlementEvaluator] so ViewModels and Compose screens
 * can gate quotas, show grace-period banners, and recommend upgrades without hard crashes.
 */
sealed class EntitlementDecision {
    data object Allowed : EntitlementDecision()

    data class AllowedWithBanner(
        val bannerMessage: String
    ) : EntitlementDecision()

    data class Denied(
        val reason: String,
        val recommendedTier: SubscriptionTier? = null
    ) : EntitlementDecision()

    val isPermitted: Boolean
        get() = this is Allowed || this is AllowedWithBanner
}

data class QuotaUsageSnapshot(
    val activeCustomerCount: Int = 0,
    val activeTechnicianCount: Int = 0
)

/**
 * Provider-agnostic billing adapter seam prepared for future Phase 6 monetization
 * (Stripe Billing / Google Play Billing webhooks). No live payment processing is performed here.
 */
data class BillingSyncMetadata(
    val provider: String = "",
    val externalCustomerId: String = "",
    val subscriptionTier: SubscriptionTier = SubscriptionTier.SOLO,
    val subscriptionStatus: SubscriptionStatus = SubscriptionStatus.TRIALING,
    val currentPeriodEndMs: Long = 0L
)

interface BillingEntitlementProvider {
    val providerId: String
    suspend fun fetchLatestEntitlement(tenantId: String): Result<BillingSyncMetadata>
}

/**
 * Central subscription & feature-entitlement evaluator for the multi-tenant SaaS platform.
 *
 * Design guarantees:
 * 1. Founding Rainbow Pools tenant (`isFoundingTenant == true` or `id == tenant_rainbow_pools`)
 *    is permanently grandfathered with full access.
 * 2. `PAST_DUE` accounts enter a grace period: field technicians can still submit service reports
 *    uninterrupted while owners/admins see a non-blocking billing reminder banner.
 * 3. `SUSPENDED` accounts enter read-only & export mode: historical data export remains allowed,
 *    while creating new operational records or AI calls is paused until reactivated.
 */
object SubscriptionEntitlementEvaluator {

    fun isFoundingGrandfathered(profile: TenantProfile): Boolean {
        return profile.isFoundingTenant ||
            TenantContextManager.sanitizeTenantId(profile.id) == TenantConstants.FOUNDING_TENANT_ID
    }

    fun effectiveLimits(profile: TenantProfile): TenantLimits {
        if (isFoundingGrandfathered(profile)) {
            return TenantLimits(
                maxTechnicians = Int.MAX_VALUE,
                maxCustomers = Int.MAX_VALUE,
                allowCommercialPools = true,
                allowDirectEmail = true,
                allowGeminiAi = true
            )
        }
        return profile.limits
    }

    fun evaluate(
        profile: TenantProfile,
        action: EntitlementAction,
        usage: QuotaUsageSnapshot = QuotaUsageSnapshot()
    ): EntitlementDecision {
        // Founding Rainbow Pools tenant always retains full unrestricted capability.
        if (isFoundingGrandfathered(profile)) {
            return EntitlementDecision.Allowed
        }

        // Data export is always permitted (even when suspended) so companies retain data portability.
        if (action == EntitlementAction.EXPORT_TENANT_DATA) {
            return EntitlementDecision.Allowed
        }

        val status = profile.resolvedStatus()
        val tier = profile.resolvedTier()
        val limits = profile.limits

        // Suspended workspace -> read-only mode across all mutating & billable features.
        if (status == SubscriptionStatus.SUSPENDED) {
            return EntitlementDecision.Denied(
                reason = "${profile.name} workspace is currently suspended (read-only mode). Contact support or reactivate your plan to resume changes.",
                recommendedTier = tier
            )
        }

        // Check feature flags and numeric quotas
        val quotaFailure: EntitlementDecision.Denied? = when (action) {
            EntitlementAction.ADD_CUSTOMER -> {
                if (usage.activeCustomerCount >= limits.maxCustomers) {
                    val nextTier = nextTierForCustomers(usage.activeCustomerCount + 1)
                    EntitlementDecision.Denied(
                        reason = "Customer limit reached (${usage.activeCustomerCount}/${limits.maxCustomers} on ${tierLabel(tier)}). Upgrade to add more pools.",
                        recommendedTier = nextTier
                    )
                } else null
            }
            EntitlementAction.ADD_TECHNICIAN -> {
                if (usage.activeTechnicianCount >= limits.maxTechnicians) {
                    val nextTier = nextTierForTechnicians(usage.activeTechnicianCount + 1)
                    EntitlementDecision.Denied(
                        reason = "Technician seat limit reached (${usage.activeTechnicianCount}/${limits.maxTechnicians} on ${tierLabel(tier)}). Upgrade to add staff.",
                        recommendedTier = nextTier
                    )
                } else null
            }
            EntitlementAction.MANAGE_COMMERCIAL_POOLS -> {
                if (!limits.allowCommercialPools) {
                    EntitlementDecision.Denied(
                        reason = "Multi-body commercial facilities & compliance logs require the Commercial Enterprise plan.",
                        recommendedTier = SubscriptionTier.COMMERCIAL_ENTERPRISE
                    )
                } else null
            }
            EntitlementAction.SEND_DIRECT_EMAIL -> {
                if (!limits.allowDirectEmail) {
                    EntitlementDecision.Denied(
                        reason = "Direct customer report emailing is not enabled on your current plan.",
                        recommendedTier = SubscriptionTier.GROWTH
                    )
                } else null
            }
            EntitlementAction.USE_GEMINI_AI -> {
                if (!limits.allowGeminiAi) {
                    EntitlementDecision.Denied(
                        reason = "AI Water Chemistry & Route Assistant requires the Growth or Commercial Enterprise plan.",
                        recommendedTier = SubscriptionTier.GROWTH
                    )
                } else null
            }
            EntitlementAction.SUBMIT_FIELD_SERVICE_REPORT -> null
            EntitlementAction.EXPORT_TENANT_DATA -> null
        }

        if (quotaFailure != null) return quotaFailure

        // Grace period handling: PAST_DUE permits uninterrupted field operations with an admin banner.
        if (status == SubscriptionStatus.PAST_DUE) {
            return EntitlementDecision.AllowedWithBanner(
                bannerMessage = "Subscription past due — grace period active. Field routes continue normally; please update billing soon to avoid read-only suspension."
            )
        }

        return EntitlementDecision.Allowed
    }

    fun tierLabel(tier: SubscriptionTier): String = when (tier) {
        SubscriptionTier.SOLO -> "Solo Operator"
        SubscriptionTier.GROWTH -> "Growth Team"
        SubscriptionTier.COMMERCIAL_ENTERPRISE -> "Commercial Enterprise"
    }

    private fun nextTierForCustomers(needed: Int): SubscriptionTier = when {
        needed <= SubscriptionTier.GROWTH.maxCustomers -> SubscriptionTier.GROWTH
        else -> SubscriptionTier.COMMERCIAL_ENTERPRISE
    }

    private fun nextTierForTechnicians(needed: Int): SubscriptionTier = when {
        needed <= SubscriptionTier.GROWTH.maxTechnicians -> SubscriptionTier.GROWTH
        else -> SubscriptionTier.COMMERCIAL_ENTERPRISE
    }
}
