package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.WaterChemistryReading
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class WaterChemistryRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun saveReading_validPayload_savesAndObservesReading() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = WaterChemistryRepository(firestore)
        val docId = "chem_${UUID.randomUUID().toString().replace("-", "")}"

        val reading = WaterChemistryReading(
            id = docId,
            userId = uid,
            customerId = "cust_test_01",
            customerName = "Crystal Cove Pool",
            poolGallons = 18000,
            poolType = "Saltwater",
            ph = 7.4,
            freeChlorine = 3.2,
            totalAlkalinity = 95,
            technicianName = "Robert Offenbacker",
            notes = "Water balanced and clear",
            statusSummary = "Balanced"
        )

        val saveResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.saveReading(uid, reading)
        }
        assertTrue("Expected save to succeed: ${saveResult.exceptionOrNull()}", saveResult.isSuccess)
        assertEquals(docId, saveResult.getOrThrow())

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeReadingsForCustomer(uid, "cust_test_01")
                .first { list -> list.any { it.id == docId } }
        }
        val fetched = observed.first { it.id == docId }
        assertEquals(7.4, fetched.ph, 0.001)
        assertEquals(3.2, fetched.freeChlorine, 0.001)
        assertEquals(95, fetched.totalAlkalinity)
        assertNotNull(fetched.createdAt)
    }

    @Test
    fun saveReading_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        signInTestUser(BOB_EMAIL)

        val bobRepo = WaterChemistryRepository(firestore)
        val spoofReading = WaterChemistryReading(
            id = "chem_${UUID.randomUUID().toString().replace("-", "")}",
            userId = aliceUid,
            customerId = "cust_test_01",
            customerName = "Crystal Cove Pool",
            ph = 7.4,
            freeChlorine = 3.0,
            totalAlkalinity = 100
        )

        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.saveReading(aliceUid, spoofReading)
        }
        assertTrue("Expected cross-user write to fail", result.isFailure)
        val firestoreEx = result.exceptionOrNull()?.unwrapFirestoreException()
        assertNotNull("Expected FirebaseFirestoreException", firestoreEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
    }

    @Test
    fun observeReadings_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = WaterChemistryRepository(firestore)

        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeAllReadings("alice_unauth_uid").first()
            }
            fail("Expected PERMISSION_DENIED for unauthenticated listener")
        } catch (ex: Exception) {
            val firestoreEx = ex.unwrapFirestoreException()
            assertNotNull("Expected nested FirebaseFirestoreException, got $ex", firestoreEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "alice_chem@test.com"
        const val BOB_EMAIL = "bob_chem@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
