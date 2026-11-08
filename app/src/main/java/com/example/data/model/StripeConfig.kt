package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stripe_config")
data class StripeConfig(
    @PrimaryKey val id: Int = 1,
    val stripeAccountId: String = "acct_1N9PoolPro789",
    val publishableKey: String = "pk_test_51MzPoolCleaningLiveSec99",
    val secretKey: String = "sk_test_51MzPoolCleaningSecretKey",
    val isConnected: Boolean = true,
    val isLiveMode: Boolean = false,
    val autoInvoicingEnabled: Boolean = true,
    val sendReceiptOnPayment: Boolean = true,
    val biometricLockEnabled: Boolean = true,
    val masterPin: String = "1234",
    val companyName: String = "Rainbow Pools",
    val companyEmail: String = "service@rainbowpools.com",
    val companyPhone: String = "(555) 438-7665",
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)
