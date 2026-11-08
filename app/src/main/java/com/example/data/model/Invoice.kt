package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val customerId: String,
    val customerName: String,
    val customerEmail: String,
    val amount: Double,
    val issueDate: Long = System.currentTimeMillis(),
    val dueDate: Long = System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000),
    val status: String = "PENDING", // DRAFT, PENDING, PAID, OVERDUE
    val description: String = "Monthly Full Pool Maintenance & Chemical Service",
    val stripeCheckoutUrl: String = "",
    val stripePaymentIntentId: String = "",
    val paymentMethod: String = "", // Stripe Card, ACH, Cash, Check
    val paidDate: Long? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val lastModified: Long = System.currentTimeMillis()
)
