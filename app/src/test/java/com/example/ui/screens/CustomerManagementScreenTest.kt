package com.example.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.model.Customer
import com.example.data.model.FirestoreCustomer
import com.example.data.model.Technician
import com.example.ui.CustomerManagementUiState
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class CustomerManagementScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleClients = listOf(
        FirestoreCustomer(
            id = "cust_1",
            userId = "uid_1",
            name = "Marcus Vance",
            phone = "813-555-0101",
            email = "marcus@example.com",
            address = "100 Blue Lagoon Way",
            poolGallons = 16000,
            poolType = "Saltwater",
            surfaceType = "Pebble",
            monthlyRate = 185.0,
            serviceDayOfWeek = "Monday",
            assignedTechnician = "Robert Offenbacker",
            isActive = true
        ),
        FirestoreCustomer(
            id = "cust_2",
            userId = "uid_1",
            name = "Clara Sterling",
            phone = "813-555-0202",
            email = "clara@example.com",
            address = "405 Bayshore Terrace",
            poolGallons = 12000,
            poolType = "Chlorine",
            surfaceType = "Plaster",
            monthlyRate = 155.0,
            serviceDayOfWeek = "Tuesday",
            assignedTechnician = "Robert Offenbacker",
            isActive = false
        )
    )

    @Test
    fun `directory lists Firestore clients and supports add, edit, and delete callbacks`() {
        var addedClient: FirestoreCustomer? = null
        var editedClient: FirestoreCustomer? = null
        var deletedClient: FirestoreCustomer? = null

        composeRule.setContent {
            MyApplicationTheme {
                CustomerManagementContent(
                    uiState = CustomerManagementUiState.Success(sampleClients),
                    isMutating = false,
                    technicians = listOf(Technician(id = "t1", name = "Robert Offenbacker", isLead = true)),
                    localFallbackCustomers = emptyList(),
                    onNavigateBack = {},
                    onRetry = {},
                    onAddCustomer = { addedClient = it },
                    onUpdateCustomer = { editedClient = it },
                    onToggleActive = {},
                    onDeleteCustomer = { deletedClient = it },
                    onImportLocalCustomers = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_management_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Marcus Vance").assertIsDisplayed()
        composeRule.onNodeWithText("Clara Sterling").assertIsDisplayed()

        // Filter to Active only -> Clara Sterling hidden
        composeRule.onNodeWithTag("admin_status_filter_active").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Marcus Vance").assertIsDisplayed()

        // Edit Marcus Vance
        composeRule.onNodeWithTag("edit_customer_btn_cust_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_cust_input_name").performTextClearance()
        composeRule.onNodeWithTag("admin_cust_input_name").performTextInput("Marcus Vance Jr")
        composeRule.onNodeWithTag("admin_customer_save_btn").performClick()
        composeRule.waitForIdle()
        assertNotNull(editedClient)
        assertEquals("Marcus Vance Jr", editedClient?.name)

        // Delete Marcus Vance
        composeRule.onNodeWithTag("delete_customer_btn_cust_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_customer_confirm_delete_btn").performClick()
        composeRule.waitForIdle()
        assertNotNull(deletedClient)
        assertEquals("cust_1", deletedClient?.id)

        // Add new client via FAB
        composeRule.onNodeWithTag("admin_add_customer_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_cust_input_name").performTextInput("Nadia Solis")
        composeRule.onNodeWithTag("admin_cust_input_address").performTextInput("712 Palma Ceia Ave")
        composeRule.onNodeWithTag("admin_customer_save_btn").performClick()
        composeRule.waitForIdle()
        assertNotNull(addedClient)
        assertEquals("Nadia Solis", addedClient?.name)
        assertEquals("712 Palma Ceia Ave", addedClient?.address)
    }

    @Test
    fun `empty firestore state offers local upload when Room has fallback accounts`() {
        var importTriggered = false

        composeRule.setContent {
            MyApplicationTheme {
                CustomerManagementContent(
                    uiState = CustomerManagementUiState.Success(emptyList()),
                    isMutating = false,
                    technicians = emptyList(),
                    localFallbackCustomers = listOf(
                        Customer(
                            id = "c1",
                            name = "Local Pool",
                            phone = "",
                            email = "",
                            address = "101 Main St",
                            latitude = 27.95,
                            longitude = -82.45
                        )
                    ),
                    onNavigateBack = {},
                    onRetry = {},
                    onAddCustomer = {},
                    onUpdateCustomer = {},
                    onToggleActive = {},
                    onDeleteCustomer = {},
                    onImportLocalCustomers = { importTriggered = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_empty_clients_card").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_sync_local_customers_btn").performClick()
        assertEquals(true, importTriggered)
    }
}
