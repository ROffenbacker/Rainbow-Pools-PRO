package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class FirestoreCustomer(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val latitude: Double = 27.9506,
    val longitude: Double = -82.4572,
    val gateCode: String = "",
    val petWarning: String = "",
    val poolGallons: Int = 15000,
    val poolType: String = "Chlorine",
    val surfaceType: String = "Plaster",
    val equipmentNotes: String = "Hayward 1.5HP pump, Pentair Sand Filter",
    val notes: String = "",
    val monthlyRate: Double = 165.0,
    val serviceDayOfWeek: String = "Monday",
    val stopOrder: Int = 1,
    val assignedTechnician: String = "Robert Offenbacker",
    val isActive: Boolean = true,
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val propertyType: String = PropertyType.RESIDENTIAL.name,
    val commercialFacilityName: String = "",
    val pumpRoomCode: String = "",
    val lastModified: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toRoomCustomer(
        syncStatus: SyncStatus = SyncStatus.SYNCED
    ): Customer = Customer(
        id = id,
        name = name,
        phone = phone,
        email = email,
        address = address,
        latitude = latitude,
        longitude = longitude,
        gateCode = gateCode,
        petWarning = petWarning,
        poolGallons = poolGallons,
        poolType = poolType,
        surfaceType = surfaceType,
        equipmentNotes = equipmentNotes,
        notes = notes,
        monthlyRate = monthlyRate,
        serviceDayOfWeek = serviceDayOfWeek,
        stopOrder = stopOrder,
        assignedTechnician = assignedTechnician,
        isActive = isActive,
        syncStatus = syncStatus,
        tenantId = tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID },
        propertyType = propertyType.ifBlank { PropertyType.RESIDENTIAL.name },
        commercialFacilityName = commercialFacilityName,
        pumpRoomCode = pumpRoomCode,
        lastModified = lastModified.takeIf { it > 0L }
            ?: updatedAt?.toDate()?.time
            ?: createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
    )
}

fun Customer.toFirestoreCustomer(userId: String): FirestoreCustomer = FirestoreCustomer(
    id = id,
    userId = userId,
    name = name,
    phone = phone,
    email = email,
    address = address,
    latitude = latitude,
    longitude = longitude,
    gateCode = gateCode,
    petWarning = petWarning,
    poolGallons = poolGallons,
    poolType = poolType,
    surfaceType = surfaceType,
    equipmentNotes = equipmentNotes,
    notes = notes,
    monthlyRate = monthlyRate,
    serviceDayOfWeek = serviceDayOfWeek,
    stopOrder = stopOrder,
    assignedTechnician = assignedTechnician,
    isActive = isActive,
    tenantId = tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID },
    propertyType = propertyType.ifBlank { PropertyType.RESIDENTIAL.name },
    commercialFacilityName = commercialFacilityName,
    pumpRoomCode = pumpRoomCode,
    lastModified = lastModified
)

fun DocumentSnapshot.toFirestoreCustomerOrNull(fallbackUserId: String = ""): FirestoreCustomer? {
    if (!exists()) return null
    val docName = getString("name")?.trim().orEmpty()
    val docAddress = getString("address")?.trim().orEmpty()
    if (docName.isEmpty() && docAddress.isEmpty()) return null

    val estCreatedAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    val estUpdatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    val rawLastMod = (get("lastModified") as? Number)?.toLong()
        ?: estUpdatedAt?.toDate()?.time
        ?: estCreatedAt?.toDate()?.time
        ?: 0L

    return FirestoreCustomer(
        id = id,
        userId = getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUserId,
        name = docName,
        phone = getString("phone") ?: "",
        email = getString("email") ?: "",
        address = docAddress,
        latitude = (get("latitude") as? Number)?.toDouble() ?: 27.9506,
        longitude = (get("longitude") as? Number)?.toDouble() ?: -82.4572,
        gateCode = getString("gateCode") ?: "",
        petWarning = getString("petWarning") ?: "",
        poolGallons = (get("poolGallons") as? Number)?.toInt() ?: 15000,
        poolType = getString("poolType")?.takeIf { it.isNotBlank() } ?: "Chlorine",
        surfaceType = getString("surfaceType")?.takeIf { it.isNotBlank() } ?: "Plaster",
        equipmentNotes = getString("equipmentNotes") ?: "",
        notes = getString("notes") ?: "",
        monthlyRate = (get("monthlyRate") as? Number)?.toDouble() ?: 165.0,
        serviceDayOfWeek = getString("serviceDayOfWeek")?.takeIf { it.isNotBlank() } ?: "Monday",
        stopOrder = (get("stopOrder") as? Number)?.toInt() ?: 1,
        assignedTechnician = getString("assignedTechnician")?.takeIf { it.isNotBlank() } ?: "Robert Offenbacker",
        isActive = getBoolean("isActive") ?: true,
        tenantId = getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
        propertyType = getString("propertyType")?.takeIf { it.isNotBlank() } ?: PropertyType.RESIDENTIAL.name,
        commercialFacilityName = getString("commercialFacilityName") ?: "",
        pumpRoomCode = getString("pumpRoomCode") ?: "",
        lastModified = rawLastMod,
        createdAt = estCreatedAt,
        updatedAt = estUpdatedAt
    )
}
