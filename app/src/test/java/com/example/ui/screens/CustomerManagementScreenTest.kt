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

    @Test
    fun `search bar filters single letter without gmail domain false positives and supports clear`() {
        val gmailClients = listOf(
            FirestoreCustomer(
                id = "cust_amanda",
                userId = "uid_1",
                name = "Amanda & Chris Taylor",
                phone = "(813) 555-0101",
                email = "amanda.taylor@gmail.com",
                address = "6610 E Whiteway Dr, Temple Terrace, FL 33617",
                poolGallons = 30000,
                poolType = "Chlorine",
                surfaceType = "Pebble",
                notes = "Gate on left side of house",
                monthlyRate = 260.0,
                serviceDayOfWeek = "Tuesday",
                assignedTechnician = "Alex Martinez",
                isActive = true
            ),
            FirestoreCustomer(
                id = "cust_gary",
                userId = "uid_1",
                name = "Gary Green",
                phone = "(813) 555-0199",
                email = "gary.green@gmail.com",
                address = "1200 Bayshore Blvd, Tampa, FL 33606",
                poolGallons = 18000,
                poolType = "Saltwater",
                surfaceType = "Plaster",
                monthlyRate = 195.0,
                serviceDayOfWeek = "Wednesday",
                assignedTechnician = "Robert Offenbacker",
                isActive = true
            ),
            FirestoreCustomer(
                id = "cust_david",
                userId = "uid_1",
                name = "David Miller",
                phone = "(813) 555-0244",
                email = "david.miller@gmail.com",
                address = "405 Palm Ave, Brandon, FL 33511",
                poolGallons = 15000,
                poolType = "Chlorine",
                surfaceType = "Plaster",
                monthlyRate = 165.0,
                serviceDayOfWeek = "Thursday",
                assignedTechnician = "Alex Martinez",
                isActive = true
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomerManagementContent(
                    uiState = CustomerManagementUiState.Success(gmailClients),
                    isMutating = false,
                    technicians = emptyList(),
                    localFallbackCustomers = emptyList(),
                    onNavigateBack = {},
                    onRetry = {},
                    onAddCustomer = {},
                    onUpdateCustomer = {},
                    onToggleActive = {},
                    onDeleteCustomer = {},
                    onImportLocalCustomers = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 3 of 3 Client(s)").assertIsDisplayed()

        // Typing "g" must NOT match Amanda or David via "@gmail.com" or "Gate" in notes
        composeRule.onNodeWithTag("admin_customer_search").performTextInput("g")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 3 Client(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Gary Green").assertIsDisplayed()
        composeRule.onNodeWithText("Amanda & Chris Taylor").assertDoesNotExist()
        composeRule.onNodeWithText("David Miller").assertDoesNotExist()

        // Tapping the trailing clear button restores all 3 clients immediately
        composeRule.onNodeWithTag("admin_customer_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 3 of 3 Client(s)").assertIsDisplayed()

        // Searching by stripped phone digits finds formatted phone number
        composeRule.onNodeWithTag("admin_customer_search").performTextInput("8135550101")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 3 Client(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Amanda & Chris Taylor").assertIsDisplayed()

        // Non-matching query displays empty card with Clear Search & Filters action
        composeRule.onNodeWithTag("admin_customer_search_clear").performClick()
        composeRule.onNodeWithTag("admin_customer_search").performTextInput("zzzzzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Matching Clients").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_clear_search_filters_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 3 of 3 Client(s)").assertIsDisplayed()
    }

    @Test
    fun `scoreCustomerSearch handles email domains, single chars, and name relevance ranking`() {
        val amandaFields = buildCustomerSearchFields(
            name = "Amanda & Chris Taylor",
            address = "6610 E Whiteway Dr, Temple Terrace, FL 33617",
            phone = "(813) 555-0101",
            email = "amanda.taylor@gmail.com",
            assignedTechnician = "Alex Martinez",
            gateCode = "1234",
            notes = "Gate on left",
            poolType = "Chlorine"
        )
        val garyFields = buildCustomerSearchFields(
            name = "Gary Green",
            address = "1200 Bayshore Blvd",
            phone = "813-555-0199",
            email = "gary@gmail.com",
            assignedTechnician = "Robert Offenbacker",
            gateCode = "",
            poolType = "Saltwater"
        )
        val addressOnlyGFields = buildCustomerSearchFields(
            name = "Victor Lopez",
            address = "7700 Garden Lane",
            phone = "813-555-0300",
            email = "victor@gmail.com",
            assignedTechnician = "Alex Martinez",
            gateCode = ""
        )

        // Single letter "g" excludes Amanda (only has @gmail.com and note "Gate")
        assertEquals(-1, scoreCustomerSearch(amandaFields, "g"))
        // Single letter "g" matches Gary (name start -> score 0) ahead of Victor (address start -> score 3)
        assertEquals(0, scoreCustomerSearch(garyFields, "g"))
        assertEquals(3, scoreCustomerSearch(addressOnlyGFields, "g"))
        // Explicit email domain search still works when '@' or '.' is typed
        assertEquals(5, scoreCustomerSearch(amandaFields, "@gmail.com"))
        // Single letter "c" matches "Chris" in name, does NOT match Victor who has no C word
        assertEquals(1, scoreCustomerSearch(amandaFields, "c"))
        assertEquals(-1, scoreCustomerSearch(addressOnlyGFields, "c"))
    }
}
