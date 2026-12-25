package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.components.CommercialComplianceTab
import com.example.ui.components.DocumentManagementTab
import com.example.ui.components.IntegrationMarketplaceTab
import com.example.ui.components.StormManagementTab
import com.example.ui.components.TrainingAcademyTab
import com.example.ui.components.UnifiedCommsTab
import com.example.util.BrandedPrintHelper

/**
 * Enterprise Platform Upgrades Suite uniting all six major operational upgrades:
 * - Tab 0: Florida Hurricane & Storm Management
 * - Tab 1: Commercial Pool Compliance (FAC 64E-9)
 * - Tab 2: Rainbow Pools Training Academy
 * - Tab 3: Unified Communications Center (AI-Assisted Replies & Consent)
 * - Tab 4: Integration Marketplace
 * - Tab 5: Digital Document Management (Agreements, E-Signatures, Warranties, SDS)
 */
@Composable
fun PlatformUpgradesScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current

    val suiteState by viewModel.platformUpgradesState.collectAsStateWithLifecycle()
    val requestedInitialTab by viewModel.enterpriseSuiteInitialTab.collectAsStateWithLifecycle()
    val customers by viewModel.visibleCustomers.collectAsStateWithLifecycle()
    val technicians by viewModel.allTechnicians.collectAsStateWithLifecycle()
    val reports by viewModel.visibleReports.collectAsStateWithLifecycle()
    val equipment by viewModel.allPoolEquipment.collectAsStateWithLifecycle()
    val liveWeather by viewModel.liveWeatherState.collectAsStateWithLifecycle()
    val currentTech by viewModel.currentTechnician.collectAsStateWithLifecycle()
    val activeTenantId by viewModel.activeTenantId.collectAsStateWithLifecycle()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsStateWithLifecycle()
    val emailConfig by viewModel.emailConfig.collectAsStateWithLifecycle()
    val branding by viewModel.activeBranding.collectAsStateWithLifecycle()
    val companyName = branding.companyName.ifBlank { "Rainbow Pools" }

    var selectedTab by rememberSaveable { mutableIntStateOf(requestedInitialTab) }
    LaunchedEffect(requestedInitialTab) {
        selectedTab = requestedInitialTab.coerceIn(0, 5)
    }

    val tabs = listOf(
        "Storm Command",
        "Commercial 64E-9",
        "Training Academy",
        "Unified Comms",
        "Integrations",
        "Documents & SDS"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("platform_upgrades_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("platform_upgrades_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enterprise Operations Suite",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Storm • Commercial 64E-9 • Academy • Comms • Integrations • Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    divider = {}
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTab == idx) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("platform_upgrades_tab_$idx")
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                when (selectedTab) {
                    0 -> StormManagementTab(
                        stormEvent = suiteState.stormEvent,
                        customers = customers,
                        technicians = technicians,
                        consents = suiteState.commConsents,
                        liveWeather = liveWeather,
                        companyName = companyName,
                        hasAdminAccess = hasAdminAccess,
                        canSendEmailDirectly = emailConfig.isConfiguredForDirectSend,
                        onUpdateStormEvent = { name, lvl, areas, days, eta ->
                            viewModel.updateStormEvent(name, lvl, areas, days, eta)
                        },
                        onToggleChecklistItem = { viewModel.toggleStormChecklistItem(it) },
                        onResetChecklists = { viewModel.resetStormChecklists() },
                        onBulkReschedule = { custs, newDay ->
                            viewModel.bulkRescheduleStormCustomers(custs, newDay)
                        },
                        onSendEmergencyBroadcast = { affs, body, sendEmail ->
                            viewModel.sendStormEmergencyBroadcast(context, affs, body, sendEmail)
                        },
                        onDispatchRecoveryWorkOrders = { affs, tech, date ->
                            viewModel.dispatchPostStormRecoveryWorkOrders(affs, tech, date)
                        }
                    )

                    1 -> CommercialComplianceTab(
                        policy = suiteState.compliancePolicy,
                        inspections = suiteState.inspections,
                        correctiveActions = suiteState.correctiveActions,
                        certifications = suiteState.operatorCertifications,
                        customers = customers,
                        reports = reports,
                        technicians = technicians,
                        currentTechnicianName = currentTech.name,
                        hasAdminAccess = hasAdminAccess,
                        onUpdatePolicy = { viewModel.updateCommercialInspectionPolicy(it) },
                        onRecordInspection = { viewModel.recordCommercialInspection(it) },
                        onResolveCorrectiveAction = { id, notes ->
                            viewModel.resolveComplianceCorrectiveAction(id, notes)
                        },
                        onCreateWorkOrderForAction = { viewModel.createWorkOrderFromCorrectiveAction(it) },
                        onSaveCertification = { viewModel.saveOperatorCertification(it) },
                        onDeleteCertification = { viewModel.deleteOperatorCertification(it) },
                        onExportRegulatoryPacket = { viewModel.printRegulatoryCompliancePacket(context) }
                    )

                    2 -> {
                        val linkedFirebaseUid by viewModel.linkedFirebaseUid.collectAsStateWithLifecycle()
                        TrainingAcademyTab(
                            currentTechnicianName = currentTech.name.ifBlank { "Technician" },
                            technicians = technicians,
                            progressList = suiteState.trainingProgress,
                            safetyAcknowledgments = suiteState.safetyAcknowledgments,
                            onSubmitQuiz = { mod, ans -> viewModel.submitTrainingQuiz(mod, ans) },
                            onAcknowledgeSafety = { id, title -> viewModel.acknowledgeChemicalSafetyProcedure(id, title) },
                            currentTechnicianId = currentTech.id,
                            tenantId = activeTenantId,
                            linkedFirebaseUid = linkedFirebaseUid
                        )
                    }

                    3 -> UnifiedCommsTab(
                        customers = customers,
                        messages = suiteState.commMessages,
                        appointmentRequests = suiteState.appointmentRequests,
                        consents = suiteState.commConsents,
                        onSendAndLog = { cust, ch, subj, body, ai ->
                            viewModel.sendUnifiedCommAndLog(context, cust, ch, subj, body, ai)
                        },
                        onDraftAiReply = { cust, ch, ctx ->
                            viewModel.draftAiAssistedCustomerReply(cust, ch, ctx)
                        },
                        onCreateAppointmentRequest = { cust, type, date, notes ->
                            viewModel.createAppointmentCallbackRequest(cust, type, date, notes)
                        },
                        onUpdateAppointmentStatus = { id, status ->
                            viewModel.updateAppointmentRequestStatus(id, status)
                        },
                        onConvertAppointmentToWo = { req ->
                            viewModel.convertAppointmentRequestToWorkOrder(req)
                        },
                        onUpdateConsent = { viewModel.updateCustomerCommConsent(it) }
                    )

                    4 -> IntegrationMarketplaceTab(
                        connectors = suiteState.integrations,
                        hasAdminAccess = hasAdminAccess,
                        onToggleConnector = { id, en -> viewModel.toggleIntegrationConnector(id, en) },
                        onUpdateConnectorConfig = { id, mode, lbl ->
                            viewModel.updateIntegrationConnectorConfig(id, mode, lbl)
                        },
                        onRunHealthCheck = { viewModel.runIntegrationHealthCheck(it) }
                    )

                    else -> DocumentManagementTab(
                        documents = suiteState.documents,
                        customers = customers,
                        equipmentList = equipment,
                        recentReports = reports,
                        hasAdminAccess = hasAdminAccess,
                        onCreateDocument = { viewModel.createDigitalDocument(it) },
                        onSignDocument = { id, name, strokes ->
                            viewModel.signDigitalDocument(id, name, strokes)
                        },
                        onResetSignature = { id ->
                            viewModel.resetDigitalDocumentSignature(id)
                        },
                        onShareForCustomer = { doc ->
                            viewModel.shareDigitalDocumentForCustomer(context, doc)
                        },
                        onPrintDocument = { doc -> viewModel.printDigitalDocument(context, doc) },
                        onPrintServiceReport = { rep ->
                            BrandedPrintHelper.printServiceReport(
                                context = context,
                                report = rep,
                                companyName = companyName,
                                branding = branding
                            )
                        }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
