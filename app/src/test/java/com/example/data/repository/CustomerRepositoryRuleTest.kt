package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.FirestoreCustomer
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class CustomerRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun customerCrud_addObserveUpdateDelete_succeedsForOwner() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = FirestoreCustomerRepository(firestore)
        val docId = "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}"

        val newClient = FirestoreCustomer(
            id = docId,
            userId = uid,
            name = "harborview_resort_${docId.take(6)}",
            phone = "813-555-0199",
            email = "harborview@example.com",
            address = "900 Harbour Island Pkwy, Tampa, FL",
            poolGallons = 24000,
            poolType = "Saltwater",
            surfaceType = "Pebble",
            monthlyRate = 245.0,
            serviceDayOfWeek = "Thursday",
            assignedTechnician = "Robert Offenbacker",
            isActive = true
        )

        val addResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addCustomer(uid, newClient)
        }
        assertTrue("Expected addCustomer to succeed: ${addResult.exceptionOrNull()}", addResult.isSuccess)
        assertEquals(docId, addResult.getOrThrow())

        val initialList = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeCustomers(uid).first { list -> list.any { it.id == docId } }
        }
        val fetched = initialList.first { it.id == docId }
        assertEquals("900 Harbour Island Pkwy, Tampa, FL", fetched.address)
        assertEquals(245.0, fetched.monthlyRate, 0.01)
        assertNotNull(fetched.createdAt)

        val updateResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.updateCustomer(
                uid,
                fetched.copy(monthlyRate = 275.0, isActive = false, notes = "Winter pause")
            )
        }
        assertTrue("Expected updateCustomer to succeed: ${updateResult.exceptionOrNull()}", updateResult.isSuccess)

        val updatedList = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeCustomers(uid).first { list ->
                list.any { it.id == docId && !it.isActive && it.monthlyRate == 275.0 }
            }
        }
        assertEquals("Winter pause", updatedList.first { it.id == docId }.notes)

        val deleteResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.deleteCustomer(uid, docId)
        }
        assertTrue("Expected deleteCustomer to succeed: ${deleteResult.exceptionOrNull()}", deleteResult.isSuccess)

        val afterDelete = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeCustomers(uid).first { list -> list.none { it.id == docId } }
        }
        assertFalse(afterDelete.any { it.id == docId })
    }

    @Test
    fun customerWrite_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        signInTestUser(BOB_EMAIL)

        val bobRepo = FirestoreCustomerRepository(firestore)
        val spoofClient = FirestoreCustomer(
            id = "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = aliceUid,
            name = "Cross User Spoof",
            address = "123 Unauthorized Rd"
        )

        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.addCustomer(aliceUid, spoofClient)
        }
        assertTrue("Expected cross-user write to fail", result.isFailure)
        val firestoreEx = result.exceptionOrNull()?.unwrapFirestoreException()
        assertNotNull("Expected FirebaseFirestoreException", firestoreEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
    }

    @Test
    fun observeCustomers_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = FirestoreCustomerRepository(firestore)

        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeCustomers("alice_unauth_uid").first()
            }
            fail("Expected PERMISSION_DENIED for unauthenticated listener")
        } catch (ex: Exception) {
            val firestoreEx = ex.unwrapFirestoreException()
            assertNotNull("Expected nested FirebaseFirestoreException, got $ex", firestoreEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "alice_cust@test.com"
        const val BOB_EMAIL = "bob_cust@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
