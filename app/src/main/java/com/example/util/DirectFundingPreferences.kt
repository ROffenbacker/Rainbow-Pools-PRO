package com.example.util

import android.content.Context
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.TenantConstants
import java.util.Locale

data class DirectFundingConfig(
    val zelleHandle: String = DEFAULT_ZELLE_HANDLE,
    val cashAppTag: String = DEFAULT_CASH_APP_TAG,
    val defaultPaymentMethod: String = DEFAULT_PAYMENT_METHOD
) {
    val normalizedCashAppTag: String
        get() {
            val cleaned = cashAppTag.trim().removePrefix("$").trim()
            return if (cleaned.isNotEmpty()) "$$cleaned" else ""
        }

    val cashAppPayUrl: String
        get() {
            val tag = normalizedCashAppTag
            return if (tag.isNotEmpty()) "https://cash.app/$tag" else ""
        }

    val effectiveZelleHandle: String
        get() = zelleHandle.trim().ifBlank { DEFAULT_ZELLE_HANDLE }

    fun summaryLine(): String = buildString {
        append("Zelle: ")
        append(effectiveZelleHandle)
        if (normalizedCashAppTag.isNotEmpty()) {
            append(" • Cash App: ")
            append(normalizedCashAppTag)
        } else {
            append(" • Cash App Ready")
        }
    }

    companion object {
        const val DEFAULT_PAYMENT_METHOD = "Zelle / Cash App"
        const val DEFAULT_MARK_PAID_METHOD = "Zelle"
        const val DEFAULT_ZELLE_HANDLE = "(813) 701-4485 or Robert.Offenbacker@gmail.com"
        const val DEFAULT_CASH_APP_TAG = ""
    }
}

/**
 * Lightweight per-tenant funding preferences for Zelle & Cash App direct payments.
 * Stored in SharedPreferences so Stripe configuration and Room schemas stay completely untouched
 * and Stripe can be re-enabled anytime without migration.
 */
object DirectFundingPreferences {
    private const val PREFS_NAME = "pool_direct_funding_prefs"
    private const val KEY_ZELLE_PREFIX = "zelle_handle_"
    private const val KEY_CASHAPP_PREFIX = "cashapp_tag_"

    val PAYMENT_METHOD_OPTIONS = listOf(
        "Zelle",
        "Cash App",
        "Zelle / Cash App",
        "Check",
        "Cash",
        "Stripe Card",
        "Stripe ACH Transfer"
    )

    fun load(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
        fallbackEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        fallbackPhone: String = "(813) 701-4485"
    ): DirectFundingConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val tid = tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID }
        val savedZelle = prefs.getString("$KEY_ZELLE_PREFIX$tid", null)?.trim()
        val savedCashApp = prefs.getString("$KEY_CASHAPP_PREFIX$tid", null)?.trim().orEmpty()

        val defaultZelle = buildString {
            val cleanPhone = fallbackPhone.trim()
            val cleanEmail = fallbackEmail.trim()
            if (cleanPhone.isNotEmpty() && cleanEmail.isNotEmpty()) {
                append("$cleanPhone or $cleanEmail")
            } else if (cleanPhone.isNotEmpty()) {
                append(cleanPhone)
            } else if (cleanEmail.isNotEmpty()) {
                append(cleanEmail)
            } else {
                append(DirectFundingConfig.DEFAULT_ZELLE_HANDLE)
            }
        }

        return DirectFundingConfig(
            zelleHandle = savedZelle?.takeIf { it.isNotEmpty() } ?: defaultZelle,
            cashAppTag = savedCashApp,
            defaultPaymentMethod = DirectFundingConfig.DEFAULT_PAYMENT_METHOD
        )
    }

    fun save(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
        zelleHandle: String,
        cashAppTag: String
    ): DirectFundingConfig {
        val tid = tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID }
        val cleanZelle = zelleHandle.trim()
        val rawTag = cashAppTag.trim().removePrefix("$").trim()
        val cleanCashApp = if (rawTag.isNotEmpty()) "$$rawTag" else ""

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_ZELLE_PREFIX$tid", cleanZelle)
            .putString("$KEY_CASHAPP_PREFIX$tid", cleanCashApp)
            .apply()

        return DirectFundingConfig(
            zelleHandle = cleanZelle.ifBlank { DirectFundingConfig.DEFAULT_ZELLE_HANDLE },
            cashAppTag = cleanCashApp,
            defaultPaymentMethod = DirectFundingConfig.DEFAULT_PAYMENT_METHOD
        )
    }

    fun buildSharePaymentMessage(
        invoice: Invoice,
        companyName: String,
        fundingConfig: DirectFundingConfig
    ): String = buildString {
        appendLine("Hello ${invoice.customerName},")
        appendLine()
        appendLine("Here is your pool service invoice (${invoice.invoiceNumber}) for $${"%.2f".format(Locale.US, invoice.amount)}:")
        appendLine("Service: ${invoice.description}")
        appendLine()
        if (!invoice.status.equals("PAID", ignoreCase = true)) {
            appendLine("Preferred Payment (Zelle or Cash App):")
            appendLine("• Zelle: ${fundingConfig.effectiveZelleHandle}")
            if (fundingConfig.normalizedCashAppTag.isNotEmpty()) {
                appendLine("• Cash App: ${fundingConfig.normalizedCashAppTag} (${fundingConfig.cashAppPayUrl})")
            } else {
                appendLine("• Cash App: Accepted (reply for our \$Cashtag)")
            }
            appendLine("Please include ${invoice.invoiceNumber} in the payment memo.")
        } else {
            appendLine("Status: PAID IN FULL (${invoice.paymentMethod.ifBlank { "Paid" }})")
        }
        appendLine()
        append("Thank you for choosing ${companyName.ifBlank { TenantConstants.FOUNDING_COMPANY_NAME }}!")
    }
}
