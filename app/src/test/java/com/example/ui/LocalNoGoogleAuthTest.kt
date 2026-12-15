package com.example.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.PoolApplication
import com.example.data.local.PoolDatabase
import com.example.data.model.FirestoreCustomer
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReading
import com.example.data.repository.FirestoreCustomerRepository
import com.example.data.repository.WaterChemistryRepository
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class LocalNoGoogleAuthTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: PoolApplication
    private lateinit var inMemoryDb: PoolDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.example.app")
                    .setProjectId("demo-test-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        Firebase.auth.signOut()
        app = context as PoolApplication
        inMemoryDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        inMemoryDb.close()
    }

    @Test
    fun `mainScreen opens directly to technician login and app without Google account`() {
        val viewModel = MainViewModel(app)
        // Ensure biometric lock overlay does not obscure test verification
        viewModel.unlockAppBiometricSuccess()
        assertNull(Firebase.auth.currentUser)

        composeRule.setContent {
            MyApplicationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onTriggerBiometric = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Google Sign-In blocker is NOT shown
        composeRule.onNodeWithTag("sign_in_card").assertDoesNotExist()
        composeRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()

        // Technician Login opens immediately without a Google account
        composeRule.onNodeWithTag("tech_hero_card").assertIsDisplayed()

        // Authenticating local technician enters main app Scaffold directly
        composeRule.runOnIdle {
            viewModel.authenticateTechnician(
                Technician(
                    id = "t1",
                    name = "Robert Offenbacker",
                    truckNumber = "Truck #1",
                    isLead = true
                )
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()

        // Account button opens Device-Local Mode dialog with optional Google Sign-In
        composeRule.onNodeWithTag("top_action_google_account").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Device-Local Mode (No Google Account Required)").assertIsDisplayed()
        composeRule.onNodeWithTag("account_dialog_google_signin_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        // Tapping header cloud upload button when signed out also opens the Google Sign-In prompt for 1-tap upload
        composeRule.onNodeWithTag("top_action_cloud_sync").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Device-Local Mode (No Google Account Required)").assertIsDisplayed()
        composeRule.onNodeWithText("Connect Google & Upload").assertIsDisplayed()
    }

    @Test
    fun `firestoreCustomerRepository works end to end in Room when userId is blank`() = runBlocking {
        val repo = FirestoreCustomerRepository(
            db = Firebase.firestore,
            localDao = inMemoryDb.customerDao()
        )

        val newClient = FirestoreCustomer(
            name = "Laguna Pool Oasis",
            phone = "813-555-7777",
            email = "laguna@example.com",
            address = "1024 Bay Breeze Blvd, Tampa, FL",
            poolGallons = 18500,
            poolType = "Saltwater",
            assignedTechnician = "Alex Martinez",
            isActive = true
        )

        val addResult = repo.addCustomer(userId = "", customer = newClient)
        assertTrue("Expected addCustomer to succeed without Google UID", addResult.isSuccess)
        val createdId = addResult.getOrThrow()

        val observed = repo.observeCustomers(userId = "").first()
        assertEquals(1, observed.size)
        assertEquals("Laguna Pool Oasis", observed.first().name)
        assertEquals(createdId, observed.first().id)

        val fetched = repo.getCustomerById(userId = "", customerId = createdId)
        assertTrue(fetched.isSuccess)
        assertEquals("1024 Bay Breeze Blvd, Tampa, FL", fetched.getOrNull()?.address)

        val updated = observed.first().copy(notes = "Gate lock replaced")
        val updateResult = repo.updateCustomer(userId = "", customer = updated)
        assertTrue(updateResult.isSuccess)
        assertEquals("Gate lock replaced", repo.getCustomerById("", createdId).getOrNull()?.notes)

        val deleteResult = repo.deleteCustomer(userId = "", customerId = createdId)
        assertTrue(deleteResult.isSuccess)
        assertTrue(repo.observeCustomers(userId = "").first().isEmpty())
    }

    @Test
    fun `waterChemistryRepository works end to end in Room when userId is blank`() = runBlocking {
        val repo = WaterChemistryRepository(
            db = Firebase.firestore,
            localDao = inMemoryDb.waterChemistryDao()
        )

        val reading = WaterChemistryReading(
            customerId = "cust_local_1",
            customerName = "Sunset Cove",
            poolGallons = 15000,
            poolType = "Chlorine",
            ph = 7.4,
            freeChlorine = 3.0,
            totalAlkalinity = 100,
            technicianName = "Jordan Taylor",
            notes = "Balanced locally",
            statusSummary = "Balanced"
        )

        val saveResult = repo.saveReading(userId = "", reading = reading)
        assertTrue("Expected saveReading to succeed without Google UID", saveResult.isSuccess)
        val docId = saveResult.getOrThrow()

        val allReadings = repo.observeAllReadings(userId = "").first()
        assertEquals(1, allReadings.size)
        assertEquals("Sunset Cove", allReadings.first().customerName)

        val byCustomer = repo.observeReadingsForCustomer(userId = "", customerId = "cust_local_1").first()
        assertEquals(1, byCustomer.size)

        val fetched = repo.getReadingById(userId = "", readingId = docId)
        assertTrue(fetched.isSuccess)
        assertNotNull(fetched.getOrNull())
        assertEquals(7.4, fetched.getOrNull()?.ph ?: 0.0, 0.01)

        val deleteResult = repo.deleteReading(userId = "", readingId = docId)
        assertTrue(deleteResult.isSuccess)
        assertTrue(repo.observeAllReadings(userId = "").first().isEmpty())
    }
}
