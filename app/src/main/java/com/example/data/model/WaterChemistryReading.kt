package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class WaterChemistryReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val poolGallons: Int = 15000,
    val poolType: String = "Chlorine",
    val ph: Double = 7.4,
    val freeChlorine: Double = 3.0,
    val totalAlkalinity: Int = 100,
    val technicianName: String = "",
    val notes: String = "",
    val statusSummary: String = "Balanced",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
