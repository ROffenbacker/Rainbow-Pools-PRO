# PROJECT ELEVATE 2027 — Architecture Assessment & Implementation Log

**Platform:** Rainbow Pools CRM, Field Technician App, Connected Dispatch & Web Administration Portal  
**Application Package:** `com.aistudio.poolcrm.vqrkz` (Preserved)  
**Default Identity:** Rainbow Pools (White-label multi-tenant customization preserved)

---

## 1. Baseline Architecture Inventory (Phase 0 — Verified)

| Domain | Verified Implementation | Key Files & Components |
| --- | --- | --- |
| **Native Android UI** | Kotlin + Jetpack Compose + Material 3 (`20` screens, `35+` modular components, ViewModel + `StateFlow`) | `MainScreen.kt`, `MainViewModel.kt`, `RouteScreen.kt`, `ServiceReportScreen.kt`, `AdminRoutesScreen.kt`, `TechnicianDashboardScreen.kt`, `InvoicesScreen.kt`, `CustomerPortalScreen.kt`, `CustomerManagementScreen.kt` |
| **Design System** | Material 3 theme engine (`8` theme modes including Dark, Obsidian Carbon, Deep Reef, Emerald Oasis, Coastal Sunset, Sun Glare), bundled `Plus Jakarta Sans` + `Inter`, explicit `AppShapes`, `LocalReducedMotion` accessibility support, custom white-label brand overrides | `ui/theme/Theme.kt`, `Color.kt`, `Type.kt`, `Shapes.kt`, `ui/components/ElevateDesignComponents.kt` |
| **Local Persistence** | Room SQLite (`PoolDatabase` v16 + `14` entities / `12` DAOs covering Customers, Work Orders, Invoices, Route Stops, Service Reports, Chemicals, Water Chemistry, Pool Equipment, Multi-body Water, Stripe Config, QA, Automation, Technicians) with composite tenant/date indexes & paged queries | `data/local/PoolDatabase.kt`, `*Dao.kt`, `DatabaseScalingHelper.kt` |
| **Cloud & Offline Sync** | Bidirectional Firestore sync with Google Sign-In (`CredentialManager`), offline WorkManager (`OfflineSyncWorker`), persistent field draft auto-save (`ServiceDraftManager`), delete tombstone protection, monotonic/timestamp conflict protection | `PoolRepository.kt`, `FirestoreCustomerRepository.kt`, `OfflineSyncWorker.kt`, `SyncTimestampPolicy.kt`, `OfflineSyncBanner.kt`, `ServiceDraftManager.kt` |
| **Local Wi-Fi Web Server & Portal** | Embedded TLS (`LocalSslCertificateManager` + Root CA) HTTP/HTTPS server (`LocalWebAdminServer`) serving mirrored PWA assets (`webadmin/` & `public/`, `rp-dashboard-v57`) | `util/LocalWebAdminServer.kt`, `service/LocalWebServerService.kt`, `app/src/main/assets/webadmin/*`, `public/*` |
| **Dispatch & Mapping** | Route optimization, drag-to-reorder stop sequencing with revision conflict protection, live GPS foreground tracking (`RouteTrackingService`), live traffic ETA (`RouteEtaService`), weather radar, weekly schedule visualization | `RouteOptimizer.kt`, `RouteEtaService.kt`, `WeeklyScheduleVisualization.kt`, `DailyRouteMapCard.kt` |
| **Pool Chemistry & Quality** | LSI & target-range engine, photometer spectrum sliders, explicit `Measured` / `Calculated` / `AI Suggested` provenance badges, multi-body commercial compliance (`FAC 64E-9`), inventory deduction, Service QA exception review | `ChemicalCalculator.kt`, `PoolHealthEngine.kt`, `CommercialComplianceTab.kt`, `ServiceQualityAssuranceEngine.kt`, `InteractiveChemistrySliders.kt` |
| **Business Intelligence & Estimating** | Trailing-30d realized accounting ledger vs. projected run-rate unit economics, invoice aging, profitability targets, intelligent estimator | `BusinessIntelligenceEngine.kt`, `CustomerProfitabilityEngine.kt`, `IntelligentEstimatingEngine.kt`, `ExecutiveBiComponents.kt` |
| **Customer Experience & Comms** | Customer Portal with expandable customer-safe PDF/email print summary, branded HTML/CID direct SMTP emails (`DirectEmailSender`), Stripe invoice links, SMS alerts (`SmsAlertService`), team chat (`TeamChatScreen`) | `CustomerPortalEngine.kt`, `CustomerPortalOverviewComponents.kt`, `BrandedPrintHelper.kt`, `DirectEmailSender.kt`, `SmsAlertService.kt`, `CompanyChatRepository.kt` |
| **Multi-Tenant SaaS & Security** | Tenant isolation (`TenantContextManager`, `TenantFirestoreRouter`), role-based access, feature flags (`FeatureFlagRegistry`), entitlements, PBKDF2 PIN hashing, redacted diagnostic JSON export, fail-closed auth | `EnterpriseControlCenterEngine.kt`, `FeatureFlagRegistry.kt`, `SubscriptionEntitlementEvaluator.kt`, `CredentialHasher.kt` |
| **AI Intelligence Layer** | Centralized AI Gateway with spend budgets, PII redaction, dispatch assistant, chemistry/QA advisory | `CentralAiGateway.kt`, `GeminiPoolService.kt`, `DispatchAiAssistantEngine.kt`, `AiGatewayControlComponents.kt` |
| **Automated Verification** | Full JVM & Robolectric test suite (`./gradlew :app:testDebugUnitTest`) covering sync, security, web bundle parity, multi-tenancy, billing, chemistry, offline drafts, reduced motion, notification center, compact phone layout, redacted diagnostic export | `DesktopWebAdminSyncTest.kt`, `TwoWaySyncReliabilityRegressionTest.kt`, `Phase4And5SaasPlatformTest.kt`, `SecurityAuditRegressionTest.kt`, `CompactPhoneCardLayoutTest.kt`, `MultiTenantArchitectureTest.kt` |

---

## 2. Implementation Status Ledger (Phases 0–8 Complete)

### Implemented & Verified
- **Web & App Spacing + Work Order Deletion (Prior Baseline)**:
  - Fixed `#invoices-table-wrap` and `#wo-table-wrap` column distribution (`inv-col-desc` fluid auto-width, tabular numbers, responsive stacking) across both Android local Wi-Fi server assets and Netlify `public/` bundle.
  - Added direct Work Order deletion from the Work Order edit modal and board (`btn-wo-delete-from-edit`, `deletedWorkOrderIds` tombstone sync) in the Web Portal and `WorkOrderEditDialog` on Android.
- **Phase 1 — Unified Design System Tokens & Shared Visual Components**:
  - `Color.kt`, `Shapes.kt`, `Theme.kt`, `Type.kt`: Unified M3 shape hierarchy (`6/10/14/18/24.dp`), refined optical font tracking, balanced light/dark surface contrast, hairline `outlineVariant` borders.
  - `ElevateDesignComponents.kt`: Centralized enterprise design primitives (`ElevateTokens`, `ElevateStatusTone`, `ElevateStatusBadge`, `ElevateDataProvenance`, `ElevateProvenanceBadge`, `elevateTweenSpec`, `ElevateEnterpriseCard`, `ElevateSectionHeader`, `ElevateKpiTile`, `ElevateEmptyStateCard`).
  - `OfflineSyncBanner.kt`: Adaptive light/dark theme tokens with high outdoor legibility and `48.dp` action target.
  - `MainScreen.kt`: Accessible `48.dp` navigation targets, hairline border beside `MainSideNavigationRail`, unified bottom navigation bar.
- **Phase 2 — Executive Command Center Live Telemetry, Dispatch Ergonomics & Schedule Density**:
  - `ExecutiveOperationsHubScreen.kt`, `ExecutiveBiComponents.kt`, `EnterpriseControlCenterTab.kt`, `MainScreen.kt`: Integrated live `OfflineSyncBanner`, **Live Operations Command** clickable KPI strip (`Pools`, `Repairs`, `Unpaid AR`, `Low Chem`, `QA Review`), accessible `48.dp` `"Open Invoices Ledger →"` drill-down, and unified `ElevateTokens` borders/spacing.
  - `AdminRoutesScreen.kt` + `WeeklyScheduleVisualization.kt`: Added Shift Capacity utilization bars and `ScheduleDensityLevel` (`BALANCED`, `HEAVY`, `OVER_CAPACITY`) badges on technician route plans (`admin_tech_route_plan_*`) and weekly schedule density banner (`weekly_schedule_density_banner`), plus vertical drag-and-drop stop reordering via `48.dp` handle (`route_stop_drag_handle_*`) backed by route-revision conflict checks.
  - `webadmin/index.html` & `public/index.html`: Added `computeDispatchLaneDensity`, `.dcal-density-badge` / `.dcal-cell-cap` utilization bars across Day Lanes / Tech Columns / Week Grid, live drag-hover capacity/conflict warnings (`hitTestDropTarget`), and non-blocking post-drop capacity alerts.
- **Phase 3 — Field Service Report, Water Chemistry Lab, Offline Draft Telemetry & Customer Portal Polish**:
  - `InteractiveChemistrySliders.kt` & `ServiceReportScreen.kt`: 6-step horizontal quick-jump workflow strip, elevated `ChemistryLabCard`, compact `ChemistryMeterRow`, `All Chemicals` / `Needed / Dosed` filter, 2-column haptic checklist grid, and `48.dp` touch targets.
  - `ServiceDraftManager.kt` + `MainViewModel.kt` + `ServiceReportScreen.kt`: Added tenant-scoped debounced (`350ms`) offline auto-save and crash/interruption draft recovery (`24h` TTL) paired with the non-blocking `OfflineDraftTelemetryBanner` (`service_draft_telemetry_banner`) and `48.dp` `"Reset"` action (`discard_service_draft_btn`).
  - `CustomerPortalOverviewComponents.kt`: Polished responsive narrow-screen ETA header spacing and added an expandable **Preview PDF & Email Summary** (`portal_report_preview_toggle`) inside `PortalLatestSparklingReportCard` exposing strictly customer-safe checklist, applied treatments, and `technicianNotes` with zero internal notes or credentials.
- **Phase 4 — Large-Dataset Web Table Virtualization & Sort Controls**:
  - `webadmin/index.html` & `public/index.html`: Added CSS `content-visibility: auto`, `attachVirtualListSentinel` (`IntersectionObserver` + Load More / Load All controls) across Customers (75/window), Work Orders (100/window), and Invoices (150/window) for `500+` pool scalability, plus `#cust-sort-select`, `#invoice-sort-select`, and sortable table column headers.
- **Phase 5 — Cloud Sync Parity, Tombstone Hardening, Safe Diagnostic Export & Unified Notification Center**:
  - `PoolRepository.kt`, `BackupManager.kt`, `LocalWebAdminServer.kt`: Authoritative `Source.SERVER` pulls, immediate cleanup of orphaned tombstoned/unedited seeded Room rows, colon-delimited `deleted_tombstones` export (`collection:id`), and live `lastCloudInvoicesCount` / `lastCloudInvoicesAt` parity telemetry.
  - `webadmin/{index.html,sw.js}` & `public/{index.html,sw.js}` (`rp-dashboard-v57`): `no-store` HTML fetch, removed stale-shell copy fallback, `rp_delq_sanitized_v3` 15-minute invoice delete filter expiry, and `#dashboard-sync-parity-alert` with 1-click recovery.
  - `EnterpriseControlCenterEngine.kt`: Redacted diagnostic JSON export (`buildSafeDiagnosticReportJson`, zero emails, UIDs, PINs, tokens, cert fingerprints, API keys, or customer PII).
  - `NotificationCenterEngine.kt`, `NotificationCenterTab.kt`, `ExecutiveOperationsHubScreen.kt` + Web Notification Drawer: Consolidated operational alert feed with priority filters, tenant-scoped read tracking, and per-category mute preferences.
- **Phase 6 — Enterprise Security & Performance Hardening**:
  - **Compose Stability Audit**: Annotated read-only UI/snapshot models (`ServiceReportDraft`, `UnifiedNotificationItem`, `NotificationCenterSnapshot`, `DayScheduleStats`, `CustomerArrivalEstimate`, `PortalMaintenanceRecommendation`, `CommercialComplianceRow`, `CommercialComplianceSummary`, `CustomerVacationNotice`, `CustomerAutopaySettings`, `SkipStopRecord`, `LastVisitSnapshot`) with `@Immutable` so LazyColumn/LazyRow cards skip redundant recompositions.
  - **Room Query Indexing Audit (`PoolDatabase` v16)**: Verified all 14 Room tables carry composite tenant + date/status/sync covering indexes (`index_customers_tenant_day_active_order`, `index_service_reports_tenant_cust_time`, `index_service_reports_tenant_time`, `index_invoices_tenant_status_issue`, etc.), along with paged history queries (`ServiceReportDao.getReportsForCustomerPagedForTenant`) and archived invoice windowing (`InvoiceDao.getRecentOrOpenInvoicesForTenant`). No destructive migration required.
- **Phase 7 — AI Assistive Explanations & Microinteractions**:
  - **System Reduced Motion (`LocalReducedMotion`)**: `Theme.kt` resolves `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` via `resolveSystemReducedMotion(context)` and exposes `LocalReducedMotion`; `elevateTweenSpec(reducedMotion, durationMillis)` returns `snap()` when reduced motion is active across `InteractiveChemistrySliders.kt`, `ServiceReportScreen.kt`, and `CustomerPortalOverviewComponents.kt`.
  - **Data Provenance Badges (`ElevateProvenanceBadge`)**: Explicitly distinguishes **Measured** (`Measured Readings` in Chemistry Lab & Customer Portal), **Calculated** (`Calculated LSI`, `Smart Dosage Guide`, `Technician Arrival Estimate`), and **AI Suggested** (`AI Customer Summary Assistant` in `TechNotesStudioCard`).
- **Phase 8 — Regression Coverage & Release Readiness**:
  - Expanded `Phase4And5SaasPlatformTest.kt` to verify tenant-isolated `ServiceDraftManager` persistence/24h expiration and `elevateTweenSpec` / `resolveSystemReducedMotion` / `ElevateDataProvenance`.
  - Ran the full JVM + Robolectric test suite (`./gradlew :app:testDebugUnitTest`), verified byte-identical `webadmin/` <-> `public/` PWA bundles, and verified clean Android build via `compile_applet`.

---

## 3. Modified Files (Current Sprint)
- `app/src/main/java/com/example/util/ServiceDraftManager.kt` *(new)*
- `app/src/main/java/com/example/ui/MainViewModel.kt`
- `app/src/main/java/com/example/ui/theme/Theme.kt`
- `app/src/main/java/com/example/ui/components/ElevateDesignComponents.kt`
- `app/src/main/java/com/example/ui/components/InteractiveChemistrySliders.kt`
- `app/src/main/java/com/example/ui/components/CustomerPortalOverviewComponents.kt`
- `app/src/main/java/com/example/ui/screens/ServiceReportScreen.kt`
- `app/src/main/java/com/example/util/NotificationCenterEngine.kt`
- `app/src/main/java/com/example/ui/components/WeeklyScheduleVisualization.kt`
- `app/src/main/java/com/example/util/CustomerPortalEngine.kt`
- `app/src/main/java/com/example/util/FieldTechWorkflowHelper.kt`
- `app/src/test/java/com/example/Phase4And5SaasPlatformTest.kt`
- `PROJECT_ELEVATE.md`

---

## 4. Verification Results
- `app/src/main/assets/webadmin/*` <-> `public/*` byte-for-byte parity (`rp-dashboard-v57`): **PASS**
- Full JVM & Robolectric test suite (`./gradlew :app:testDebugUnitTest`): **PASS**
- `compile_applet` full Android build: **PASS**

### Latest Hardening & Branding Sprint
- **Google Play App Icon**: Replaced launcher icon across `ic_launcher_foreground.xml`, `ic_launcher_background.xml` (`#081D38`), and all 5 `mipmap-{mdpi..xxxhdpi}` PNG sets (including circular-masked `ic_launcher_round.png`).
- **Executive Company Branding**: Added `tagline`, `licenseNumber`, `websiteUrl`, and `officeAddress` to `CompanyBranding`, upgraded `CompanyBrandingStudioCard` with a live letterhead preview and refined palettes (`Midnight Lagoon`, `Slate Aqua`, `>=48dp` touch targets), and updated `ReportShareHelper` HTML report/invoice headers and footers.
- **Dedicated Location & Equipment Photos**: Added `EquipmentCategory.SITE_LOCATION_PHOTO`, `SitePhotoCategory`, `CustomerSitePhoto`, `CustomerSitePhotoGalleryCard` (zero-permission Photo Picker + camera capture + lightbox + category filtering), and matching Web Admin Customer 360 gallery — strictly separated from weekly service report photos and excluded from hardware warranty counts/reminders. Raised `photoUrisJson` sync cap to `200,000` chars.
- **Zero-Data-Loss Database Hardening**: Removed `.fallbackToDestructiveMigration()` and `.fallbackToDestructiveMigrationOnDowngrade()` from `PoolDatabase`, enabled `PRAGMA synchronous = FULL`, `busy_timeout = 10000`, `wal_autocheckpoint = 100`, added `verifyDatabaseIntegrity()` (`PRAGMA quick_check`), and upgraded `BackupManager` with SHA-256 integrity envelopes, anti-shrink overwrite guards, 5-slot rolling recovery archives, automatic fallback restore, and a live **Database Durability & Recovery Vault** card in `EnterpriseControlCenterTab`.

### P0 Security Hardening Checkpoint (Baseline v165.0 / `versionCode = 165`, 2026-12-20)
- **Verified Tested (39/39 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - **SEC-01 & SEC-02 (`LocalWebAdminServer.kt`, `LocalWebServerSecurityTest.kt`)**: Added `/api/photo` and `/photos/*` to the protected API list, blocked arbitrary URI schemes (`content://`, `file://`, `data://`) and traversal segments (`..`, `/`, `\`, `%2f`, `%5c`, `%2e`), restricted reads to canonical paths inside `filesDir/photos/equipment` and `filesDir/photos` (10 MB max, strict opaque filename regex), switched photo headers to `Cache-Control: private, no-store, max-age=0` + `Pragma: no-cache`, and prevented non-loopback requests without a valid token from inheriting admin privileges. Confirmed by `LocalWebServerSecurityTest` (5/5) and `SecurityAuditRegressionTest` (14/14).
  - **SEC-03 (`EmailCredentialsStore.kt`, `DirectEmailGraphicsTest.kt`, `SecurityAuditRegressionTest.kt`)**: Removed reversible Base64 plaintext fallback from `encryptSecret()`. Production constructor now throws `SecurityException` when Android Keystore is unavailable while retaining legacy `b64:` read compatibility for migration. Added an `internal` test-only key provider hook to verify AES-256-GCM (`gcm1:`) round-trip encryption in unit tests without weakening production enforcement. Confirmed by `DirectEmailGraphicsTest` (7/7) and `SecurityAuditRegressionTest` (14/14).
  - **Regression & Parity Checks**: `DatabaseReliabilityAndSitePhotosTest` (3/3), `Phase4And5SaasPlatformTest` (10/10), `webadmin/{index.html,sw.js}` <-> `public/{index.html,sw.js}` byte-identical (`BYTE_IDENTICAL_OK`), `node --check` on `netlify/functions/approve-proposal.mjs`, `netlify/functions/send-email.mjs`, `public/sw.js` (`NODE_CHECK_OK`), and inline JS check on `public/customer-portal.html` (`PORTAL_JS_OK`).
  - **Preserved Identity**: `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, `versionCode = 165`, `versionName = "165.0"`, and signing configs left unchanged.
- **Implemented — Unverified (Requires Emulator / Locked npm Dependencies)**:
  - **RULE-01 & RULE-02 (`firestore.rules`)**: Enforced `ACTIVE` status across tenant admin/manager rules, added `email_verified == true` and `expiresAtMillis` checks on invitations, restricted `automation_executions` client updates to allowlisted status/approval fields, and blocked client writes to `attempts/{attemptId}`. *(Not yet executed against Firestore Emulator — `node_modules` / emulator deps not installed in this container.)*
  - **PORTAL-01 (`public/customer-portal.html`, `netlify/functions/approve-proposal.mjs`)**: Removed fake-success `catch {}` fallback (surfaces error banner without saving local approval state on non-OK/network failure), added server-side amount/signature validation and SHA-256 digest binding, and returns HTTP `503` when SMTP relay is unconfigured. *(JS syntax verified; live HTTP integration pending staging env.)*
  - **PORTAL-02 (`functions/src/index.ts`, `public/customer-portal.html`)**: Replaced internal `technicianNotes` with sanitized `customerSummary` in both backend snapshot and portal UI; tightened `submitCustomerPortalEstimateApproval` to validate signature length, block duplicate/terminal approvals, bind authoritative estimate amount/terms/signature into the digest, and write `portal_approvals` audit inside the same Firestore transaction. *(Portal JS syntax verified; `functions/` TypeScript build not yet run — `functions/node_modules` absent.)*
  - **COMMS-01 (`netlify/functions/send-email.mjs`)**: Requires `emailVerified === true` and fails closed (`403`) when `ALLOWED_ADMIN_EMAILS` is empty or omits the caller. *(JS syntax verified; live auth integration pending staging env.)*
  - **ASSET-01 (`firebase.json`)**: Added `"assets/aistudio/**"` to Firebase Hosting `hosting.ignore`. Workspace attachments in `/public/assets/aistudio/` were **not** deleted.
- **Awaiting Explicit Owner Approval / Next Bounded Tasks**:
  - Review and approve removing or relocating workspace attachments in `public/assets/aistudio/` before Netlify publish (`netlify.toml` publishes `public/` without an ignore filter).
  - Configure `ALLOWED_ADMIN_EMAILS` in Netlify environment variables before live email sending.
  - Move Twilio credentials out of `BuildConfig` in `SmsAlertService.kt` to server-side secrets and review upload keystore offline storage.
  - Install locked dependencies for `functions/` and Firestore emulator test runner (`firestore.test.js`), then verify TypeScript compile and rules matrix before any live deploy.

### P0/P1 Tenant Isolation & Truthful Offline Sync Checkpoint (v165.0, 2026-12-20 — Wave 2)
- **Aligned with `Master_App_Prompt_7774f8e7.pdf` (28-page directive & visual roadmap), `AGENTS.md`, and `MASTER_DIRECTIVE.md`.**
- **Verified Tested (21/21 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - **TEN-01 (`TenantContextManager.kt`, `MultiTenantArchitectureTest.kt`)**: Removed cross-tenant role inheritance in `switchTenant()` — switching to a tenant without an active matching membership now fails closed to `TenantRole.FIELD_TECHNICIAN`. Hardened `loadStoredMemberships()` to skip blank `tenantId` entries, default missing `role` to `FIELD_TECHNICIAN`, default missing `status` to `"SUSPENDED"`, and filter to active memberships only. Verified by `MultiTenantArchitectureTest` (6/6) and `Phase4And5SaasPlatformTest` (10/10).
  - **SYNC-01 (`DailyDispatchCacheManager.kt`, `OfflineSyncWorker.kt`, `OfflineFieldSyncTest.kt`)**: Added tenant-partitioned `FailedEmailDispatch` queue (`markOfflineEmailFailed`, `getFailedEmailDispatches`, `clearFailedOfflineEmail`). `OfflineSyncWorker` now scopes queued email flushes to `repository.activeTenantId.value`, blocks cross-tenant report dispatches, records missing reports as failed instead of falsely calling `markOfflineEmailSent`, and returns `Result.failure()` (never fake `Result.success()`) when retries exhaust with pending/failed sync work. Verified by `OfflineFieldSyncTest` (5/5).
  - **DISP-01 (`PoolRepository.kt`)**: Scoped `hasQueuedOfflineItems()` email/photo queue checks to `activeTenantId.value`, filtered post-commit `SYNCED` customer updates by `tenantId`, and keyed `reconcilePendingRouteReordersWithCloud()` by composite `(tenantId, customerId)` so identical IDs across companies cannot collide.
- **Next Bounded Tasks (Phase 1–4 Continuation)**:
  - Room schema export (`DATA-01`: `exportSchema = true` + KSP schema location + migration fixtures).
  - Server-side Twilio relay migration (removing `BuildConfig.TWILIO_*` reliance from `SmsAlertService.kt`).
  - Field Technician `Details | Report` visual polish pass aligned with the PDF outdoor-ergonomics reference (high-contrast status bar, clean Pause/Finish footer, crisp checklist states).
  - Install locked npm dependencies for `functions/` and `firestore.test.js` emulator tests before deploying `firestore.rules` + Cloud Functions + Hosting.

## 5. Known Limitations & Environment Constraints
- No Android Emulator or `adb` is present in the cloud build container; UI/layout checks rely on JVM Robolectric Compose tests and strict build verification.
- `functions/node_modules` and root `node_modules` are absent in this container, so TypeScript compilation and Firestore Emulator tests could not be executed here.
- Live Firebase/Netlify deployments (`firebase-applet-config.json` not present; project uses `app/google-services.json` + `.firebaserc`), file deletions in `public/assets/aistudio/`, outbound customer messages, paid integrations, and signing changes remain strictly gated behind explicit owner approval.
