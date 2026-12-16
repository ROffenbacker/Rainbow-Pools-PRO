# PROJECT ELEVATE 2027 — Architecture Assessment & Implementation Log

**Platform:** Rainbow Pools CRM, Field Technician App, Connected Dispatch & Web Administration Portal  
**Application Package:** `com.aistudio.poolcrm.vqrkz` (Preserved)  
**Default Identity:** Rainbow Pools (White-label multi-tenant customization preserved)

---

## 1. Baseline Architecture Inventory (Phase 0 — Verified)

| Domain | Verified Implementation | Key Files & Components |
| --- | --- | --- |
| **Native Android UI** | Kotlin + Jetpack Compose + Material 3 (`18` screens, `35+` modular components, ViewModel + `StateFlow`) | `MainScreen.kt`, `MainViewModel.kt`, `RouteScreen.kt`, `ServiceReportScreen.kt`, `AdminRoutesScreen.kt`, `TechnicianDashboardScreen.kt`, `InvoicesScreen.kt`, `CustomerPortalScreen.kt`, `CustomerManagementScreen.kt` |
| **Design System** | Material 3 theme engine (`8` theme modes including Dark, Obsidian Carbon, Deep Reef, Emerald Oasis, Coastal Sunset, Sun Glare), bundled `Plus Jakarta Sans` + `Inter`, explicit `AppShapes`, custom white-label brand overrides | `ui/theme/Theme.kt`, `Color.kt`, `Type.kt`, `Shapes.kt`, `ui/components/ElevateDesignComponents.kt` |
| **Local Persistence** | Room SQLite (`PoolDatabase` + `14` DAOs covering Customers, Work Orders, Invoices, Route Stops, Service Reports, Chemicals, Water Chemistry, Pool Equipment, Multi-body Water, Stripe Config, QA, Automation, Technicians) | `data/local/PoolDatabase.kt`, `*Dao.kt`, `DatabaseScalingHelper.kt` |
| **Cloud & Offline Sync** | Bidirectional Firestore sync with Google Sign-In (`CredentialManager`), offline WorkManager (`OfflineSyncWorker`), delete tombstone protection, monotonic/timestamp conflict protection | `PoolRepository.kt`, `FirestoreCustomerRepository.kt`, `OfflineSyncWorker.kt`, `SyncTimestampPolicy.kt`, `OfflineSyncBanner.kt` |
| **Local Wi-Fi Web Server & Portal** | Embedded TLS (`LocalSslCertificateManager` + Root CA) HTTP/HTTPS server (`LocalWebAdminServer`) serving mirrored PWA assets (`webadmin/` & `public/`, `rp-dashboard-v52`) | `util/LocalWebAdminServer.kt`, `service/LocalWebServerService.kt`, `app/src/main/assets/webadmin/*`, `public/*` |
| **Dispatch & Mapping** | Route optimization, live GPS foreground tracking (`RouteTrackingService`), live traffic ETA (`RouteEtaService`), weather radar, weekly schedule visualization | `RouteOptimizer.kt`, `RouteEtaService.kt`, `WeeklyScheduleVisualization.kt`, `DailyRouteMapCard.kt` |
| **Pool Chemistry & Quality** | LSI & target-range engine, multi-body commercial compliance (`FAC 64E-9`), inventory deduction, Service QA exception review | `ChemicalCalculator.kt`, `PoolHealthEngine.kt`, `CommercialComplianceTab.kt`, `ServiceQualityAssuranceEngine.kt` |
| **Business Intelligence & Estimating** | Trailing-30d realized accounting ledger vs. projected run-rate unit economics, invoice aging, profitability targets, intelligent estimator | `BusinessIntelligenceEngine.kt`, `CustomerProfitabilityEngine.kt`, `IntelligentEstimatingEngine.kt`, `ExecutiveBiComponents.kt` |
| **Customer Experience & Comms** | Customer Portal, branded HTML/CID direct SMTP emails (`DirectEmailSender`), Stripe invoice links, SMS alerts (`SmsAlertService`), team chat (`TeamChatScreen`) | `CustomerPortalEngine.kt`, `BrandedPrintHelper.kt`, `DirectEmailSender.kt`, `SmsAlertService.kt`, `CompanyChatRepository.kt` |
| **Multi-Tenant SaaS & Security** | Tenant isolation (`TenantContextManager`, `TenantFirestoreRouter`), role-based access, feature flags (`FeatureFlagRegistry`), entitlements, PBKDF2 PIN hashing, fail-closed auth | `EnterpriseControlCenterEngine.kt`, `FeatureFlagRegistry.kt`, `SubscriptionEntitlementEvaluator.kt`, `CredentialHasher.kt` |
| **AI Intelligence Layer** | Centralized AI Gateway with spend budgets, PII redaction, dispatch assistant, chemistry/QA advisory | `CentralAiGateway.kt`, `GeminiPoolService.kt`, `DispatchAiAssistantEngine.kt`, `AiGatewayControlComponents.kt` |
| **Automated Verification** | `38` JVM & Robolectric test suites covering sync, security, web bundle parity, multi-tenancy, billing, chemistry, compact phone layout | `DesktopWebAdminSyncTest.kt`, `SecurityAuditRegressionTest.kt`, `CompactPhoneCardLayoutTest.kt`, `MultiTenantArchitectureTest.kt` |

---

## 2. Implementation Status Ledger

### Implemented & Verified (Prior Baseline + Phase 1)
- **Web & App Spacing + Work Order Deletion**:
  - Fixed `#invoices-table-wrap` and `#wo-table-wrap` column distribution (`inv-col-desc` fluid auto-width, tabular numbers, clean responsive stacking) and modal spacing across both Android local Wi-Fi server assets and Netlify `public/` bundle (`rp-dashboard-v52`).
  - Added direct Work Order deletion from the Work Order edit modal and board (`btn-wo-delete-from-edit`, `deletedWorkOrderIds` tombstone sync) in the Web Portal and `WorkOrderEditDialog` (`delete_work_order_edit_btn`) on Android.
- **Phase 1 — Unified Design System Tokens & Shared Visual Components**:
  - `Color.kt`, `Shapes.kt`, `Theme.kt`, `Type.kt`: Unified M3 shape hierarchy (`6/10/14/18/24.dp`), refined optical font tracking, balanced light/dark surface contrast, hairline `outlineVariant` borders.
  - `ElevateDesignComponents.kt`: Centralized enterprise design primitives (`ElevateTokens`, `ElevateStatusTone`, `ElevateStatusBadge`, `ElevateEnterpriseCard`, `ElevateSectionHeader`, `ElevateKpiTile`, `ElevateEmptyStateCard`).
  - `OfflineSyncBanner.kt`: Upgraded from hardcoded light pastel colors to adaptive light/dark theme tokens while maintaining instant outdoor legibility and `48.dp` action target.
  - `MainScreen.kt`: Removed sub-`48.dp` size overrides on navigation back `IconButton`s for accessibility compliance; added crisp hairline border beside `MainSideNavigationRail` on tablet/desktop; unified flat bottom navigation bar with hairline top separator.
  - `ExecutiveOperationsHubScreen.kt` & `PlatformUpgradesScreen.kt`: Added hairline tab-header dividers and consistent `48.dp` touch target spacing.
  - Web Portal (`webadmin/index.html` & `public/index.html`): Applied executive surface tokens, obsidian dark palette alignment, hairline table/card framing, tabular numeric alignment (`font-variant-numeric: tabular-nums`), sticky header polish, and consistent focus states.

- **Phase 3 (Core Slice) — Field Service Report & Water Chemistry Lab Overhaul**:
  - `InteractiveChemistrySliders.kt`: Streamlined photometer spectrum & dosage slider geometry (`28.dp` track container, quieter resting min/max labels with active drag readout) for faster parameter entry without thumb occlusion.
  - `ServiceReportScreen.kt`: Added 6-step horizontal quick-jump workflow strip (`ServiceWorkflowStepStrip` — `1. Water Lab`, `2. Dosing`, `3. Tasks x/8`, `4. Photo & Notes`, `5. 4-Wk Trend`, `6. Send`), elevated `ChemistryLabCard` above historical charts for immediate reading input, compacted each `ChemistryMeterRow` (~45.dp shorter) so FC, pH, and Total Alkalinity fit together on phone screens, added 1-tap `All Chemicals` / `Needed / Dosed` filter in `ChemicalDosingStation`, converted the 7-item `RouteServiceChecklistCard` into a 2-column quick-tap tile grid with haptic feedback and prominent gate-lock safety confirmation, and enforced `48.dp` minimum accessible touch targets across all controls.

### Remaining Phases (Planned Roadmap)
- **Phase 2 — Executive Dashboard & Dispatch Professionalization**: Interactive drill-down navigation from BI/Control Center KPIs into filtered Work Orders, Invoices, and Route stops; conflict-checked drag-and-drop & schedule density indicators.
- **Phase 3 (Remaining) — Customer Portal & Offline Telemetry Polish**: Offline draft auto-save telemetry banner and customer portal PDF/email preview hierarchy.
- **Phase 4 — Web Administration Refinement**: Keyboard shortcut palette (`/` search, `Esc` modal close), table sorting/filtering polish, virtualized/paginated views for large customer accounts (`100+` pools).
- **Phase 5 — Intelligent Connectivity & Notification Center**: Unified health model distinguishing LAN server, Wi-Fi, internet, and Firestore retry queues with consolidated notification feed and deduplication.
- **Phase 6 — Enterprise Security & Performance Hardening**: Compose stability audit (`@Immutable` UI models), Room index audit on large datasets, redaction verification for diagnostic exports.
- **Phase 7 — AI Assistive Explanations & Microinteractions**: Reduced-motion-respecting transitions, subtle haptics on route stop check-offs, explainable badge markers distinguishing measured vs. calculated vs. AI-suggested values.
- **Phase 8 — Full Regression Suite & Release Readiness**: Expand Robolectric coverage across tablet/phone layouts and multi-day offline reconnection recovery scenarios.

---

## 3. Baseline & Phase 1 Verification Results
- Web Portal JS syntax validation (`node --check` / `new Function` across all `<script>` tags): **PASS**
- `app/src/main/assets/webadmin/*` <-> `public/*` byte-for-byte parity & `< 2,000,000` bytes bundle limit (`1,940,717` bytes): **PASS**
- Gradle Unit/Robolectric suites & `compile_applet`: Executed after Phase 1 code updates (see active verification log).

## 4. Known Limitations & Environment Constraints
- No Android Emulator or `adb` is present in the cloud build container; UI/layout checks rely on JVM Robolectric Compose tests (`CompactPhoneCardLayoutTest`, `TechnicianDashboardScreenTest`) and strict build verification.
- Billing activation, Play Console publishing steps, or live outbound customer messages remain strictly gated behind explicit operator confirmation.
