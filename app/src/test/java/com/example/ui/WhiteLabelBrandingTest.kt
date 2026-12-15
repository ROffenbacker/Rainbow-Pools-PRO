package com.example.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.CompanyBranding
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.TenantConstants
import com.example.data.model.TenantMembership
import com.example.data.model.TenantRole
import com.example.data.repository.PoolRepository
import com.example.ui.components.CompanyBrandingStudioCard
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalCompanyBranding
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.contrastingOnColor
import com.example.ui.theme.parseBrandingColorOrNull
import com.example.util.ReportShareHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhiteLabelBrandingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repository: PoolRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("tenant_context_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PoolRepository(context, db)
    }

    @After
    fun tearDown() {
        repository.close()
        db.close()
    }

    @Test
    fun themeAppliesCustomBrandingAndPreservesRainbowPoolsDefault() {
        var defaultPrimary: Color? = null
        var defaultBrandName: String? = null
        var customPrimary: Color? = null
        var customBrandName: String? = null

        composeRule.setContent {
            MyApplicationTheme(
                themeMode = AppThemeMode.LIGHT,
                companyBranding = CompanyBranding()
            ) {
                defaultPrimary = MaterialTheme.colorScheme.primary
                defaultBrandName = LocalCompanyBranding.current.companyName
            }
            MyApplicationTheme(
                themeMode = AppThemeMode.LIGHT,
                companyBranding = CompanyBranding(
                    companyName = "Emerald Coast Commercial Pools",
                    primaryColorHex = "#059669",
                    secondaryColorHex = "#064E3B",
                    accentColorHex = "#FBBF24",
                    isCustomThemeEnabled = true
                )
            ) {
                customPrimary = MaterialTheme.colorScheme.primary
                customBrandName = LocalCompanyBranding.current.companyName
            }
        }
        composeRule.waitForIdle()

        assertEquals(TenantConstants.FOUNDING_COMPANY_NAME, defaultBrandName)
        assertEquals("Emerald Coast Commercial Pools", customBrandName)
        assertEquals(parseBrandingColorOrNull("#059669"), customPrimary)
        assertNotEquals(defaultPrimary, customPrimary)

        // Verify WCAG contrast calculation picks light text for dark navy and dark text for bright gold
        assertEquals(Color.White, contrastingOnColor(parseBrandingColorOrNull("#064E3B")!!))
        assertEquals(Color(0xFF0B1F3A), contrastingOnColor(parseBrandingColorOrNull("#FBBF24")!!))
        assertNull(parseBrandingColorOrNull("not-a-color"))
    }

    @Test
    fun brandingStudioCardAllowsEditingNameColorsSwitchAndSwitchingTenants() {
        var savedBranding: CompanyBranding? = null
        var switchedTenantId: String? = null
        var resetCalled = false

        val memberships = listOf(
            TenantMembership(
                tenantId = TenantConstants.FOUNDING_TENANT_ID,
                companyName = "Rainbow Pools",
                role = TenantRole.COMPANY_OWNER.name
            ),
            TenantMembership(
                tenantId = "tenant_blue_wave",
                companyName = "Blue Wave Pools",
                role = TenantRole.COMPANY_OWNER.name
            )
        )

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CompanyBrandingStudioCard(
                        activeTenantId = TenantConstants.FOUNDING_TENANT_ID,
                        activeBranding = CompanyBranding(),
                        availableMemberships = memberships,
                        onSwitchTenant = { switchedTenantId = it },
                        onSaveBranding = { savedBranding = it },
                        onResetBranding = { resetCalled = true },
                        onRegisterCompany = { _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("branding_studio_card").assertIsDisplayed()
        composeRule.onNodeWithTag("tenant_switcher_chip_tenant_blue_wave").performScrollTo().performClick()
        assertEquals("tenant_blue_wave", switchedTenantId)

        composeRule.onNodeWithTag("branding_company_name_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("branding_company_name_input").performScrollTo().performTextInput("Apex Pool Care")
        composeRule.onNodeWithTag("branding_primary_hex_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("branding_primary_hex_input").performScrollTo().performTextInput("#4F46E5")
        composeRule.onNodeWithTag("branding_custom_theme_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("branding_save_button").performScrollTo().assertIsEnabled().performClick()

        assertEquals("Apex Pool Care", savedBranding?.companyName)
        assertEquals("#4F46E5", savedBranding?.primaryColorHex)
        assertTrue(savedBranding?.isCustomThemeEnabled == true)

        composeRule.onNodeWithTag("branding_reset_button").performScrollTo().performClick()
        assertTrue(resetCalled)
    }

    @Test
    fun outboundHtmlReportsAndInvoicesRespectWhiteLabelBrandingAndBlockXssLogos() {
        val report = ServiceReport(
            id = "rep_brand_1",
            customerId = "cust_1",
            customerName = "Sunset Resort HOA",
            address = "100 Resort Way, Clearwater FL",
            technicianName = "Jordan Lee",
            serviceTimestamp = 1735689600000L,
            freeChlorine = 3.0,
            pH = 7.4,
            totalAlkalinity = 95,
            waterClarity = "Crystal Clear"
        )
        val invoice = Invoice(
            id = "inv_brand_1",
            invoiceNumber = "INV-9001",
            customerId = "cust_1",
            customerName = "Sunset Resort HOA",
            customerEmail = "hoa@example.com",
            amount = 450.0,
            issueDate = 1735689600000L,
            dueDate = 1736899200000L,
            status = "PENDING",
            description = "Monthly Commercial Pool Service"
        )

        val customBranding = CompanyBranding(
            companyName = "Emerald Coast Pools",
            logoUrl = "https://cdn.emeraldcoastpools.example/logo.png",
            primaryColorHex = "#059669",
            secondaryColorHex = "#064E3B",
            accentColorHex = "#FBBF24",
            supportPhone = "(727) 555-0199",
            supportEmail = "service@emeraldcoastpools.example",
            isCustomThemeEnabled = true
        )

        val reportHtml = ReportShareHelper.formatHtmlReport(
            report = report,
            branding = customBranding
        )
        assertTrue(reportHtml.contains("Emerald Coast Pools"))
        assertTrue(reportHtml.contains("EMERALD COAST POOLS"))
        assertTrue(reportHtml.contains("#059669"))
        assertTrue(reportHtml.contains("#064E3B"))
        assertTrue(reportHtml.contains("https://cdn.emeraldcoastpools.example/logo.png"))
        assertFalse("Non-founding brand must not leak Rainbow Pools street address", reportHtml.contains("5350 Bogdonoff Drive"))

        val invoiceHtml = ReportShareHelper.formatHtmlInvoice(
            invoice = invoice,
            branding = customBranding
        )
        assertTrue(invoiceHtml.contains("Emerald Coast Pools"))
        assertTrue(invoiceHtml.contains("#059669"))
        assertTrue(invoiceHtml.contains("https://cdn.emeraldcoastpools.example/logo.png"))
        assertFalse(invoiceHtml.contains("5350 Bogdonoff Drive"))

        // Logo sanitizer must reject javascript: and SVG XSS payloads while allowing raster data URIs
        assertNull(ReportShareHelper.sanitizeBrandLogoUrl("javascript:alert(1)"))
        assertNull(ReportShareHelper.sanitizeBrandLogoUrl("data:image/svg+xml;base64,PHN2Zy8+"))
        assertNull(ReportShareHelper.sanitizeBrandLogoUrl("https://evil.example/logo.svg"))
        assertEquals(
            "data:image/png;base64,iVBORw0KGgo=",
            ReportShareHelper.sanitizeBrandLogoUrl("data:image/png;base64,iVBORw0KGgo=")
        )

        // Default Rainbow Pools report preserves founding branding intact
        val foundingHtml = ReportShareHelper.formatHtmlReport(report = report)
        assertTrue(foundingHtml.contains("RAINBOW POOLS"))
        assertTrue(foundingHtml.contains("5350 Bogdonoff Drive"))
    }

    @Test
    fun repositoryLiveTenantSwitchingIsolatesCustomersAcrossCompanies() = runBlocking {
        // Save customer in founding Rainbow Pools workspace
        repository.switchActiveTenant(TenantConstants.FOUNDING_TENANT_ID)
        repository.saveCustomer(
            Customer(
                id = "cust_founding_phase2",
                name = "Founding Customer",
                address = "100 Main St",
                phone = "555-0100",
                email = "founding@example.com",
                poolGallons = 15000,
                serviceDayOfWeek = "Monday",
                latitude = 27.9506,
                longitude = -82.4572
            )
        )

        // Register a second independent company workspace and save a customer inside it
        val newTenant = repository.registerCompanyTenant(
            companyName = "Blue Wave Commercial",
            primaryColorHex = "#059669",
            secondaryColorHex = "#064E3B",
            accentColorHex = "#FBBF24"
        )
        repository.saveCustomer(
            Customer(
                id = "cust_bluewave_phase2",
                name = "Blue Wave Resort",
                address = "200 Ocean Blvd",
                phone = "555-0200",
                email = "resort@bluewave.example",
                poolGallons = 45000,
                serviceDayOfWeek = "Tuesday",
                latitude = 27.9659,
                longitude = -82.8001
            )
        )

        val blueWaveCustomers = repository.getAllCustomers().first()
        assertEquals(listOf("cust_bluewave_phase2"), blueWaveCustomers.map { it.id })
        assertEquals(newTenant.tenantId, blueWaveCustomers.first().tenantId)

        // Switch back to founding Rainbow Pools workspace -> Blue Wave customer must not leak
        repository.switchActiveTenant(TenantConstants.FOUNDING_TENANT_ID)
        val foundingCustomers = repository.getAllCustomers().first()
        assertTrue(foundingCustomers.any { it.id == "cust_founding_phase2" })
        assertFalse(foundingCustomers.any { it.id == "cust_bluewave_phase2" })
    }

    @Test
    fun webPwaHasMultiTenantSwitcherSlugSupportAndExactAssetParity() {
        val rootDir = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "public/index.html").exists() }
            ?: error("Could not locate project root containing public/index.html")

        val publicHtmlFile = File(rootDir, "public/index.html")
        val assetHtmlFile = File(rootDir, "app/src/main/assets/webadmin/index.html")
        assertTrue(publicHtmlFile.exists())
        assertTrue(assetHtmlFile.exists())

        val publicContent = publicHtmlFile.readText()
        val assetContent = assetHtmlFile.readText()
        assertEquals("public/index.html and Android webadmin asset must be byte-for-byte identical", publicContent, assetContent)

        assertTrue(publicContent.contains("id=\"tenant-switcher\""))
        assertTrue(publicContent.contains("id=\"btn-add-tenant-company\""))
        assertTrue(publicContent.contains("TenantWorkspaceManager"))
        assertTrue(publicContent.contains("params.get(\"tenant\")"))
        assertTrue(publicContent.contains("pool_crm_offline_state_"))
        assertTrue(publicContent.contains("rainbow_pools_offline_state_v1"))
        assertTrue(publicContent.contains("Offline-First • IndexedDB"))
    }
}
