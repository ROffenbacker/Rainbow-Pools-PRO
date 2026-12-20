package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.firebase.firestore.IgnoreExtraProperties
import org.json.JSONObject

object TenantConstants {
    const val FOUNDING_TENANT_ID = "tenant_rainbow_pools"
    const val FOUNDING_COMPANY_NAME = "Rainbow Pools"
    const val FOUNDING_PRIMARY_HEX = "#0288D1"
    const val FOUNDING_SECONDARY_HEX = "#00ACC1"
    const val FOUNDING_ACCENT_HEX = "#FFB300"
}

enum class TenantRole(val isAdminLevel: Boolean) {
    COMPANY_OWNER(true),
    COMPANY_ADMIN(true),
    COMPANY_MANAGER(true),
    LEAD_TECHNICIAN(false),
    FIELD_TECHNICIAN(false),
    PLATFORM_ADMIN(false);

    companion object {
        fun fromString(raw: String?): TenantRole {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: FIELD_TECHNICIAN
        }
    }
}

enum class PropertyType(val label: String) {
    RESIDENTIAL("Residential"),
    COMMERCIAL("Commercial");

    companion object {
        fun fromString(raw: String?): PropertyType {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: RESIDENTIAL
        }
    }
}

enum class SubscriptionTier(val maxTechnicians: Int, val maxCustomers: Int) {
    SOLO(maxTechnicians = 1, maxCustomers = 80),
    GROWTH(maxTechnicians = 5, maxCustomers = 350),
    COMMERCIAL_ENTERPRISE(maxTechnicians = 100, maxCustomers = 10000);

    companion object {
        fun fromString(raw: String?): SubscriptionTier {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: COMMERCIAL_ENTERPRISE
        }
    }
}

enum class SubscriptionStatus {
    ACTIVE,
    TRIALING,
    PAST_DUE,
    SUSPENDED;

    companion object {
        fun fromString(raw: String?): SubscriptionStatus {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: ACTIVE
        }
    }
}

@IgnoreExtraProperties
data class CompanyBranding(
    val companyName: String = TenantConstants.FOUNDING_COMPANY_NAME,
    val primaryColorHex: String = TenantConstants.FOUNDING_PRIMARY_HEX,
    val secondaryColorHex: String = TenantConstants.FOUNDING_SECONDARY_HEX,
    val accentColorHex: String = TenantConstants.FOUNDING_ACCENT_HEX,
    val logoUrl: String = "",
    val reportHeaderBannerUrl: String = "",
    val customerPortalTitle: String = "Rainbow Pools Client Portal",
    val supportPhone: String = "",
    val supportEmail: String = "",
    val tagline: String = "",
    val licenseNumber: String = "",
    val websiteUrl: String = "",
    val officeAddress: String = "",
    val isCustomThemeEnabled: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("companyName", companyName)
        put("primaryColorHex", primaryColorHex)
        put("secondaryColorHex", secondaryColorHex)
        put("accentColorHex", accentColorHex)
        put("logoUrl", logoUrl)
        put("reportHeaderBannerUrl", reportHeaderBannerUrl)
        put("customerPortalTitle", customerPortalTitle)
        put("supportPhone", supportPhone)
        put("supportEmail", supportEmail)
        put("tagline", tagline)
        put("licenseNumber", licenseNumber)
        put("websiteUrl", websiteUrl)
        put("officeAddress", officeAddress)
        put("isCustomThemeEnabled", isCustomThemeEnabled)
    }

    companion object {
        fun fromJson(json: JSONObject?): CompanyBranding {
            if (json == null) return CompanyBranding()
            return CompanyBranding(
                companyName = json.optString("companyName", TenantConstants.FOUNDING_COMPANY_NAME)
                    .ifBlank { TenantConstants.FOUNDING_COMPANY_NAME },
                primaryColorHex = normalizeHexColor(
                    json.optString("primaryColorHex", TenantConstants.FOUNDING_PRIMARY_HEX),
                    TenantConstants.FOUNDING_PRIMARY_HEX
                ),
                secondaryColorHex = normalizeHexColor(
                    json.optString("secondaryColorHex", TenantConstants.FOUNDING_SECONDARY_HEX),
                    TenantConstants.FOUNDING_SECONDARY_HEX
                ),
                accentColorHex = normalizeHexColor(
                    json.optString("accentColorHex", TenantConstants.FOUNDING_ACCENT_HEX),
                    TenantConstants.FOUNDING_ACCENT_HEX
                ),
                logoUrl = json.optString("logoUrl", ""),
                reportHeaderBannerUrl = json.optString("reportHeaderBannerUrl", ""),
                customerPortalTitle = json.optString("customerPortalTitle", "Rainbow Pools Client Portal"),
                supportPhone = json.optString("supportPhone", ""),
                supportEmail = json.optString("supportEmail", ""),
                tagline = json.optString("tagline", ""),
                licenseNumber = json.optString("licenseNumber", ""),
                websiteUrl = json.optString("websiteUrl", ""),
                officeAddress = json.optString("officeAddress", ""),
                isCustomThemeEnabled = json.optBoolean("isCustomThemeEnabled", false)
            )
        }

        fun normalizeHexColor(raw: String?, fallback: String): String {
            val cleaned = raw?.trim().orEmpty()
            return if (Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$").matches(cleaned)) {
                cleaned.uppercase()
            } else {
                fallback
            }
        }
    }
}

@androidx.annotation.Keep
@IgnoreExtraProperties
data class TenantLimits(
    val maxTechnicians: Int = 25,
    val maxCustomers: Int = 1000,
    val allowCommercialPools: Boolean = true,
    val allowDirectEmail: Boolean = true,
    val allowGeminiAi: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("maxTechnicians", maxTechnicians)
        put("maxCustomers", maxCustomers)
        put("allowCommercialPools", allowCommercialPools)
        put("allowDirectEmail", allowDirectEmail)
        put("allowGeminiAi", allowGeminiAi)
    }

    companion object {
        fun forTier(tier: SubscriptionTier): TenantLimits = when (tier) {
            SubscriptionTier.SOLO -> TenantLimits(
                maxTechnicians = tier.maxTechnicians,
                maxCustomers = tier.maxCustomers,
                allowCommercialPools = false,
                allowDirectEmail = true,
                allowGeminiAi = false
            )
            SubscriptionTier.GROWTH -> TenantLimits(
                maxTechnicians = tier.maxTechnicians,
                maxCustomers = tier.maxCustomers,
                allowCommercialPools = false,
                allowDirectEmail = true,
                allowGeminiAi = true
            )
            SubscriptionTier.COMMERCIAL_ENTERPRISE -> TenantLimits(
                maxTechnicians = tier.maxTechnicians,
                maxCustomers = tier.maxCustomers,
                allowCommercialPools = true,
                allowDirectEmail = true,
                allowGeminiAi = true
            )
        }

        fun fromJson(json: JSONObject?): TenantLimits {
            if (json == null) return TenantLimits()
            return TenantLimits(
                maxTechnicians = json.optInt("maxTechnicians", 25).coerceAtLeast(1),
                maxCustomers = json.optInt("maxCustomers", 1000).coerceAtLeast(1),
                allowCommercialPools = json.optBoolean("allowCommercialPools", true),
                allowDirectEmail = json.optBoolean("allowDirectEmail", true),
                allowGeminiAi = json.optBoolean("allowGeminiAi", true)
            )
        }
    }
}

@androidx.annotation.Keep
@IgnoreExtraProperties
data class TenantProfile(
    val id: String = TenantConstants.FOUNDING_TENANT_ID,
    val name: String = TenantConstants.FOUNDING_COMPANY_NAME,
    val legalName: String = "Rainbow Pools Unlimited LLC",
    val phone: String = "(813) 701-4485",
    val email: String = "service@rainbowpools.com",
    val address: String = "",
    val timezone: String = "America/New_York",
    val currency: String = "USD",
    val subscriptionTier: String = SubscriptionTier.COMMERCIAL_ENTERPRISE.name,
    val subscriptionStatus: String = SubscriptionStatus.ACTIVE.name,
    val isFoundingTenant: Boolean = true,
    val branding: CompanyBranding = CompanyBranding(),
    val limits: TenantLimits = TenantLimits(),
    // Phase 6 billing integration seams (no live payment processing yet)
    val billingProvider: String = "",
    val externalCustomerId: String = "",
    val currentPeriodEnd: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun resolvedTier(): SubscriptionTier = SubscriptionTier.fromString(subscriptionTier)
    fun resolvedStatus(): SubscriptionStatus = SubscriptionStatus.fromString(subscriptionStatus)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("legalName", legalName)
        put("phone", phone)
        put("email", email)
        put("address", address)
        put("timezone", timezone)
        put("currency", currency)
        put("subscriptionTier", subscriptionTier)
        put("subscriptionStatus", subscriptionStatus)
        put("isFoundingTenant", isFoundingTenant)
        put("branding", branding.toJson())
        put("limits", limits.toJson())
        put("billingProvider", billingProvider)
        put("externalCustomerId", externalCustomerId)
        put("currentPeriodEnd", currentPeriodEnd)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun foundingDefault(): TenantProfile = TenantProfile(
            id = TenantConstants.FOUNDING_TENANT_ID,
            name = TenantConstants.FOUNDING_COMPANY_NAME,
            subscriptionTier = SubscriptionTier.COMMERCIAL_ENTERPRISE.name,
            subscriptionStatus = SubscriptionStatus.ACTIVE.name,
            isFoundingTenant = true,
            branding = CompanyBranding(),
            limits = TenantLimits.forTier(SubscriptionTier.COMMERCIAL_ENTERPRISE)
        )

        fun trialDefaultFor(tenantId: String, companyName: String, branding: CompanyBranding = CompanyBranding(companyName = companyName)): TenantProfile =
            TenantProfile(
                id = tenantId,
                name = companyName,
                legalName = companyName,
                subscriptionTier = SubscriptionTier.SOLO.name,
                subscriptionStatus = SubscriptionStatus.TRIALING.name,
                isFoundingTenant = tenantId == TenantConstants.FOUNDING_TENANT_ID,
                branding = branding,
                limits = TenantLimits.forTier(SubscriptionTier.SOLO),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

        fun fromJson(json: JSONObject?): TenantProfile {
            if (json == null) return foundingDefault()
            val id = json.optString("id", TenantConstants.FOUNDING_TENANT_ID)
                .ifBlank { TenantConstants.FOUNDING_TENANT_ID }
            val tier = SubscriptionTier.fromString(json.optString("subscriptionTier", SubscriptionTier.COMMERCIAL_ENTERPRISE.name))
            return TenantProfile(
                id = id,
                name = json.optString("name", TenantConstants.FOUNDING_COMPANY_NAME)
                    .ifBlank { TenantConstants.FOUNDING_COMPANY_NAME },
                legalName = json.optString("legalName", ""),
                phone = json.optString("phone", ""),
                email = json.optString("email", ""),
                address = json.optString("address", ""),
                timezone = json.optString("timezone", "America/New_York"),
                currency = json.optString("currency", "USD"),
                subscriptionTier = tier.name,
                subscriptionStatus = SubscriptionStatus.fromString(json.optString("subscriptionStatus", SubscriptionStatus.ACTIVE.name)).name,
                isFoundingTenant = json.optBoolean("isFoundingTenant", id == TenantConstants.FOUNDING_TENANT_ID),
                branding = CompanyBranding.fromJson(json.optJSONObject("branding")),
                limits = if (json.has("limits")) TenantLimits.fromJson(json.optJSONObject("limits")) else TenantLimits.forTier(tier),
                billingProvider = json.optString("billingProvider", ""),
                externalCustomerId = json.optString("externalCustomerId", ""),
                currentPeriodEnd = json.optLong("currentPeriodEnd", 0L),
                createdAt = json.optLong("createdAt", 0L),
                updatedAt = json.optLong("updatedAt", 0L)
            )
        }
    }
}

@androidx.annotation.Keep
@IgnoreExtraProperties
data class TenantInvitation(
    val id: String = "",
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val companyName: String = TenantConstants.FOUNDING_COMPANY_NAME,
    val email: String = "",
    val role: String = TenantRole.FIELD_TECHNICIAN.name,
    val status: String = "PENDING", // PENDING, ACCEPTED, REVOKED
    val inviteCode: String = "",
    val createdByUid: String = "",
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L
) {
    fun resolvedRole(): TenantRole = TenantRole.fromString(role)
    fun isPending(nowMs: Long = System.currentTimeMillis()): Boolean =
        status.equals("PENDING", ignoreCase = true) && (expiresAt <= 0L || expiresAt > nowMs)
}

@androidx.annotation.Keep
@IgnoreExtraProperties
data class TenantAuditLog(
    val id: String = "",
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val targetPath: String = "",
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@androidx.annotation.Keep
@IgnoreExtraProperties
data class TenantMembership(
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val userId: String = "",
    val companyName: String = TenantConstants.FOUNDING_COMPANY_NAME,
    val role: String = TenantRole.COMPANY_OWNER.name,
    val status: String = "ACTIVE",
    val technicianId: String = "",
    val branding: CompanyBranding = CompanyBranding(),
    val updatedAt: Long = 0L
) {
    fun resolvedRole(): TenantRole = TenantRole.fromString(role)
    fun isActiveMembership(): Boolean = status.equals("ACTIVE", ignoreCase = true)
}

/**
 * Supports residential single-pool accounts as well as commercial properties (HOAs, resorts,
 * apartments, waterparks) with multiple distinct bodies of water and compliance thresholds.
 */
@Entity(
    tableName = "bodies_of_water",
    foreignKeys = [
        ForeignKey(
            entity = Customer::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tenantId"], name = "index_bodies_of_water_tenantId"),
        Index(value = ["customerId"], name = "index_bodies_of_water_customerId"),
        Index(value = ["tenantId", "syncStatus"], name = "index_bodies_of_water_tenant_syncStatus")
    ]
)
data class BodyOfWater(
    @PrimaryKey val id: String,
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val customerId: String,
    val name: String, // e.g., "Main Competition Pool", "North Spa", "Kiddie Splash Pad"
    val waterType: String = "POOL", // POOL, SPA, WADING_POOL, SPLASH_PAD, FOUNTAIN
    val gallons: Int = 15000,
    val surfaceType: String = "Plaster",
    val sanitizerType: String = "Chlorine",
    val targetPh: Double = 7.4,
    val targetChlorine: Double = 3.0,
    val minFlowRateGpm: Double = 0.0,
    val maxFilterPressurePsi: Double = 30.0,
    val requiresDailyLog: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val lastModified: Long = System.currentTimeMillis()
)
