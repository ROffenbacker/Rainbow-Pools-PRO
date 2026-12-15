package com.example.util

import com.example.data.model.CommChannel
import com.example.data.model.CommercialInspectionPolicy
import com.example.data.model.CommercialInspectionRecord
import com.example.data.model.CorrectiveActionSeverity
import com.example.data.model.Customer
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.DigitalDocumentCategory
import com.example.data.model.DigitalDocumentRecord
import com.example.data.model.OperatorCertification
import com.example.data.model.PlatformUpgradesJsonCodec
import com.example.data.model.PlatformUpgradesState
import com.example.data.model.StormAlertLevel
import com.example.data.model.StormEventState
import com.example.data.model.StripeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlatformUpgradesEngineTest {

    @Test
    fun stormManagement_identifiesAffectedFloridaCustomersAndRespectsConsent() {
        val customers = listOf(
            Customer(
                id = "c_comm",
                name = "Bayshore HOA Pool",
                address = "100 Bayshore Blvd, Tampa, FL 33609",
                phone = "813-555-0101",
                email = "hoa@bayshore.test",
                latitude = 27.91,
                longitude = -82.49,
                serviceDayOfWeek = "Thursday",
                propertyType = "COMMERCIAL",
                poolType = "Chlorine",
                surfaceType = "Plaster"
            ),
            Customer(
                id = "c_fiberglass",
                name = "Smith Residence",
                address = "420 Palm Dr, Tampa, FL 33609",
                phone = "813-555-0102",
                email = "smith@example.test",
                latitude = 27.92,
                longitude = -82.50,
                serviceDayOfWeek = "Thursday",
                propertyType = "RESIDENTIAL",
                poolType = "Salt",
                surfaceType = "Fiberglass"
            ),
            Customer(
                id = "c_other_day",
                name = "Jones Residence",
                address = "900 Oak Ln, Orlando, FL 32801",
                phone = "407-555-0103",
                email = "jones@example.test",
                latitude = 28.54,
                longitude = -81.38,
                serviceDayOfWeek = "Monday",
                propertyType = "RESIDENTIAL"
            )
        )
        val storm = StormEventState(
            stormName = "Hurricane Milton",
            alertLevel = StormAlertLevel.HURRICANE_WARNING,
            targetAreasCsv = "Tampa, 33609",
            targetDays = listOf("Thursday"),
            checklists = StormManagementEngine.defaultFloridaChecklists()
        )
        val consents = mapOf(
            "c_fiberglass" to CustomerCommunicationConsent(
                customerId = "c_fiberglass",
                stormEmergencyAlertsOptIn = false
            )
        )

        val affected = StormManagementEngine.identifyAffectedCustomers(customers, storm, consents)
        assertEquals(2, affected.size)
        // Commercial accounts sort first
        assertEquals("c_comm", affected[0].customer.id)
        assertTrue(affected[0].hasEmergencyConsent)
        assertTrue(affected[0].riskTags.any { it.contains("Commercial") })
        // Hydrostatic risk tagged and emergency opt-out respected
        assertEquals("c_fiberglass", affected[1].customer.id)
        assertFalse(affected[1].hasEmergencyConsent)
        assertTrue(affected[1].riskTags.any { it.contains("Hydrostatic") })
    }

    @Test
    fun commercialCompliance_flagsClosureViolationsAndTracksCertExpirations() {
        val policy = CommercialInspectionPolicy(
            poolFreeChlorineMin = 1.0,
            poolFreeChlorineMax = 10.0,
            phMin = 7.2,
            phMax = 7.8,
            maxCyanuricAcidPpm = 40.0
        )
        val failingInspection = CommercialInspectionRecord(
            customerId = "c_comm",
            customerName = "Bayshore HOA",
            inspectorName = "Alex",
            freeChlorine = 0.4,
            ph = 8.1,
            cyanuricAcid = 65.0,
            mainDrainVisible = false,
            vgbCoversCompliant = true
        )

        val eval = CommercialComplianceEngine.evaluateInspection(failingInspection, policy)
        assertFalse(eval.passed)
        assertEquals(CorrectiveActionSeverity.IMMEDIATE_CLOSURE, eval.highestSeverity)
        assertTrue(eval.findings.size >= 4)

        val now = 1_750_000_000_000L
        val expiredCert = OperatorCertification(
            holderName = "Alex",
            licenseNumber = "CPO-111",
            expiresAtMillis = now - 86_400_000L
        )
        val expiringSoonCert = OperatorCertification(
            holderName = "Jamie",
            licenseNumber = "CPO-222",
            expiresAtMillis = now + 20L * 86_400_000L
        )
        assertEquals(CertExpirationStatus.EXPIRED, CommercialComplianceEngine.evaluateCertificationStatus(expiredCert, now))
        assertEquals(CertExpirationStatus.EXPIRING_SOON, CommercialComplianceEngine.evaluateCertificationStatus(expiringSoonCert, now))

        val html = CommercialComplianceEngine.buildRegulatoryComplianceHtml(
            companyName = "Rainbow Pools",
            policy = policy,
            commercialCustomers = emptyList(),
            inspections = listOf(failingInspection.copy(passed = false, findings = eval.findings)),
            reports = emptyList(),
            correctiveActions = emptyList(),
            certifications = listOf(expiredCert)
        )
        assertTrue(html.contains("Commercial Pool Regulatory Compliance Packet"))
        assertTrue(html.contains("CPO-111"))
    }

    @Test
    fun trainingAcademy_gradesQuizzesAndIssuesCertificateCodes() {
        val module = TrainingAcademyEngine.MODULES.first()
        val allCorrect = module.quiz.associate { it.id to it.correctIndex }
        val passResult = TrainingAcademyEngine.gradeQuiz(module, allCorrect, "Robert Offenbacker")
        assertTrue(passResult.passed)
        assertEquals(100, passResult.scorePercent)
        assertTrue(passResult.certificateCode.startsWith("RPTA-"))

        val allWrong = module.quiz.associate { it.id to ((it.correctIndex + 1) % it.options.size) }
        val failResult = TrainingAcademyEngine.gradeQuiz(module, allWrong, "Robert Offenbacker")
        assertFalse(failResult.passed)
        assertEquals(0, failResult.scorePercent)
        assertEquals("", failResult.certificateCode)
    }

    @Test
    fun unifiedComms_enforcesChannelConsentAndIntegrationsReflectLiveStripe() {
        val consent = CustomerCommunicationConsent(
            customerId = "c1",
            smsServiceAlertsOptIn = false,
            emailReportsAndBillingOptIn = true,
            stormEmergencyAlertsOptIn = true
        )
        assertFalse(UnifiedCommsEngine.isChannelPermitted(consent, CommChannel.SMS, isEmergency = false))
        assertTrue(UnifiedCommsEngine.isChannelPermitted(consent, CommChannel.EMAIL, isEmergency = false))
        assertTrue(UnifiedCommsEngine.isChannelPermitted(consent, CommChannel.SMS, isEmergency = true))

        val connectors = IntegrationMarketplaceEngine.defaultConnectors(
            stripeConfig = StripeConfig(isConnected = true, publishableKey = "pk_live_test")
        )
        val stripe = connectors.find { it.id == "int_stripe" }
        assertNotNull(stripe)
        assertTrue(stripe!!.enabled)
    }

    @Test
    fun documentManagement_computesDigestAndRoundTripsFullSuiteJson() {
        val doc = DocumentManagementEngine.defaultDocuments("Rainbow Pools").first()
        val digest = DocumentManagementEngine.computeSignatureDigest(
            documentId = doc.id,
            signerName = "Jane Client",
            signedAtMillis = 1_700_000_000_000L,
            bodyContent = doc.bodyContent
        )
        assertEquals(16, digest.length)

        val signedDoc = doc.copy(
            signedByName = "Jane Client",
            signedAtMillis = 1_700_000_000_000L,
            signatureDigest = digest
        )
        val html = DocumentManagementEngine.buildPrintableDocumentHtml(signedDoc, "Rainbow Pools")
        assertTrue(html.contains("ELECTRONICALLY SIGNED"))
        assertTrue(html.contains(digest))

        val state = PlatformUpgradesState(
            stormEvent = StormEventState(stormName = "Hurricane Helene", alertLevel = StormAlertLevel.HURRICANE_WATCH),
            documents = listOf(signedDoc)
        )
        val json = PlatformUpgradesJsonCodec.encode(state)
        val decoded = PlatformUpgradesJsonCodec.decode(json)
        assertNotNull(decoded)
        assertEquals("Hurricane Helene", decoded!!.stormEvent.stormName)
        assertEquals(StormAlertLevel.HURRICANE_WATCH, decoded.stormEvent.alertLevel)
        assertEquals(1, decoded.documents.size)
        assertTrue(decoded.documents.first().isSigned)
    }
}
