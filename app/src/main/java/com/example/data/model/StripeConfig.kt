package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stripe_config",
    indices = [Index(value = ["tenantId"], name = "index_stripe_config_tenantId")]
)
data class StripeConfig(
    @PrimaryKey val id: Int = 1,
    val stripeAccountId: String = "",
    val publishableKey: String = "",
    val secretKey: String = "",
    val isConnected: Boolean = false,
    val isLiveMode: Boolean = false,
    val autoInvoicingEnabled: Boolean = true,
    val sendReceiptOnPayment: Boolean = true,
    val biometricLockEnabled: Boolean = true,
    val masterPin: String = "1234",
    val companyName: String = "Rainbow Pools",
    val companyEmail: String = "service@rainbowpools.com",
    val companyPhone: String = "(555) 438-7665",
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = System.currentTimeMillis()
)
