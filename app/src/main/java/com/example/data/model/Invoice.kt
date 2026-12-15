package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "invoices",
    indices = [
        Index(value = ["tenantId"], name = "index_invoices_tenantId"),
        Index(value = ["tenantId", "customerId", "issueDate"], name = "index_invoices_tenant_cust_issue"),
        Index(value = ["tenantId", "status", "issueDate"], name = "index_invoices_tenant_status_issue"),
        Index(value = ["tenantId", "issueDate"], name = "index_invoices_tenant_issue"),
        Index(value = ["tenantId", "syncStatus"], name = "index_invoices_tenant_syncStatus")
    ]
)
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
    val paymentMethod: String = "Zelle / Cash App", // Zelle, Cash App, Check, Cash, Stripe Card, ACH
    val paidDate: Long? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = System.currentTimeMillis()
)
