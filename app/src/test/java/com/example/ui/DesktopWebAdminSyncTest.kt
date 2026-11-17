package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.PoolApplication
import com.example.data.local.PoolDatabase
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BackupManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.auth
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class DesktopWebAdminSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: PoolApplication
    private lateinit var db: PoolDatabase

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
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `backupManager exports and imports desktop web admin JSON including company parameters`() = runBlocking {
        // Seed customer and company chemical parameters on Android
        db.customerDao().insertCustomer(
            Customer(
                id = "cust_desktop_1",
                name = "Sunset Lagoon",
                phone = "555-1234",
                email = "sunset@example.com",
                address = "900 Ocean Blvd",
                latitude = 27.95,
                longitude = -82.45,
                serviceDayOfWeek = "Wednesday",
                stopOrder = 2,
                monthlyRate = 195.0
            )
        )
        app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "chemical_parameters",
                CompanyChemicalParameters(liquidChlorineUnit = "oz", targetPh = 7.5).toJson()
            )
            .apply()

        val exportedFile = BackupManager.createAutoBackup(app, db)
        assertNotNull(exportedFile)
        val exportedJson = JSONObject(exportedFile!!.readText())
        assertTrue(exportedJson.has("customers"))
        assertTrue(exportedJson.has("company_parameters"))
        assertEquals("oz", exportedJson.getJSONObject("company_parameters").getString("liquidChlorineUnit"))

        // Simulate edits made in Desktop Web Admin Portal and re-imported
        val editedFromDesktop = JSONObject().apply {
            put("version", 2)
            put("customers", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "cust_desktop_1")
                    put("name", "Sunset Lagoon Updated")
                    put("phone", "555-1234")
                    put("email", "sunset@example.com")
                    put("address", "900 Ocean Blvd")
                    put("latitude", 27.95)
                    put("longitude", -82.45)
                    put("monthlyRate", 225.0)
                    put("serviceDayOfWeek", "Friday")
                    put("stopOrder", 1)
                })
            })
            put("company_parameters", JSONObject().apply {
                put("liquidChlorineUnit", "qt")
                put("targetChlorine", 4.0)
                put("targetPh", 7.3)
            })
        }

        val restored = BackupManager.restoreFromJson(app, db, editedFromDesktop)
        assertTrue(restored)

        val updatedCustomer = db.customerDao().getCustomerById("cust_desktop_1")
        assertNotNull(updatedCustomer)
        assertEquals("Sunset Lagoon Updated", updatedCustomer?.name)
        assertEquals("Friday", updatedCustomer?.serviceDayOfWeek)
        assertEquals(225.0, updatedCustomer?.monthlyRate ?: 0.0, 0.01)

        val paramsJson = app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .getString("chemical_parameters", null)
        val params = CompanyChemicalParameters.fromJson(paramsJson)
        assertEquals("qt", params.liquidChlorineUnit)
        assertEquals(4.0, params.targetChlorine, 0.01)
    }

    @Test
    fun `settingsScreen shows desktop web admin portal card and sync actions`() {
        val viewModel = MainViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    viewModel = viewModel,
                    onTestBiometric = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_admin_portal_card").assertIsDisplayed()
        composeRule.onNodeWithText("Desktop Web Admin Portal").assertIsDisplayed()
        composeRule.onNodeWithTag("open_web_admin_button").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_web_admin_url_button").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_web_admin_now_button").assertIsDisplayed()
        composeRule.onNodeWithTag("import_desktop_json_button").assertIsDisplayed()
    }
}
