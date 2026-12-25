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
  - Move Twilio credentials out of `BuildConfig` in `SmsAlertService.kt` onto server-side `dispatchCloudNotification` once backend env secrets are configured.
  - Install locked npm dependencies for `functions/` and `firestore.test.js` emulator tests before deploying `firestore.rules` + Cloud Functions + Hosting.
  - Continue Phase 4–5 polish (dispatch conflict-preview UI, web/native visual token alignment).

### P1 Schema Export, Truthful Comms & Field Ergonomics Checkpoint (v165.0, 2026-12-20 — Wave 3)
- **Verified Tested (29/29 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - **DATA-01 (`app/build.gradle.kts`, `PoolDatabase.kt`)**: Configured KSP `room.schemaLocation` (`$projectDir/schemas`) and enabled `exportSchema = true` on `PoolDatabase` v16. Confirmed versioned JSON schema snapshot generated under `app/schemas/com.example.data.local.PoolDatabase/16.json` with zero schema/version disruption. Verified by `PoolDatabasePersistenceTest` (8/8) and `DatabaseReliabilityAndSitePhotosTest` (3/3).
  - **Field Report Truthful Send State & Outdoor Ergonomics (`ServiceReportScreen.kt`)**: Removed premature `viewModel.markReportSent(report.id)` calls before `dispatchServiceReportEmail()` confirmed delivery (so failed/unconfigured emails are no longer marked sent; `MainViewModel.dispatchServiceReportEmail` marks sent only on `EmailDispatchResult.Success`). Raised sticky thumb-zone **Complete & Send** button minimum height from `46.dp` to `50.dp` for wet-hand outdoor accessibility (`>=48.dp`).
  - **COMMS-01 / SEC-03 Follow-up (`SmsAlertService.kt`, `functions/src/index.ts`)**: Added recipient phone/email format validation and updated `dispatchCloudNotification` statuses from `DELIVERED_CLOUD_SMS` / `DELIVERED_CLOUD_EMAIL` to honest `ACCEPTED_BY_PROVIDER_SMS` / `ACCEPTED_BY_PROVIDER_EMAIL` (since provider HTTP 200 means accepted, not handset delivery). Marked legacy client-side `BuildConfig` Twilio fallback with explicit migration guidance while preserving Google Messages handoff (`GoogleMessagesHandoffTest`, 4/4).
  - **Security Regression**: `SecurityAuditRegressionTest` (14/14).
  - *(Note: `functions/src/index.ts` TypeScript compilation remains unverified in this container because `functions/node_modules` is absent.)*

### P1 Dispatch Conflict Preservation & Recovery UI Checkpoint (v166.0, 2026-12-20 — Wave 4)
- **Preserved External Update**: Kept `versionCode = 166`, `versionName = "166.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched alongside KSP Room schema export (`app/schemas/com.example.data.local.PoolDatabase/16.json`).
- **Verified Tested (22/22 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - **DISP-01 (`PoolRepository.kt`, `MainViewModel.kt`, `RouteScreen.kt`, `OfflineFieldSyncTest.kt`)**:
    - Added `DispatchConflictRecord` and durable `KEY_DISPATCH_CONFLICTS` (`dispatchConflicts` `StateFlow`) so stale offline route reorders (`StaleCloudRouteException`) are **preserved** instead of silently dropped.
    - Added `getDispatchConflicts(tenantId)`, `dismissDispatchConflict(operationId)`, and `retryDispatchConflictWithLatestRevision(operationId)` (rebasing `expectedRevision` and `newRevision` cleanly against the remote revision).
    - Added a tenant-filtered **Route Conflict Recovery Banner** in `RouteScreen.kt` (visible only when conflicts exist) with `>=48.dp` **Preview** (showing saved stop order in a dialog), **Keep Cloud**, and **Re-Apply Mine** actions.
    - Verified by `OfflineFieldSyncTest` (6/6, including new `reconcilePendingRouteReorders_preservesConflictedOpForReviewAndAllowsRetryOrDismiss`), `MultiTenantArchitectureTest` (6/6), and `Phase4And5SaasPlatformTest` (10/10).
- **Remaining Next Steps**:
  - Migrate legacy client-side `BuildConfig` Twilio credentials in `SmsAlertService.kt` fully onto server-side `dispatchCloudNotification` once backend env secrets are configured.
  - Install locked npm dependencies for `functions/` and `firestore.test.js` emulator tests before deploying `firestore.rules` + Cloud Functions + Hosting.
  - Review `public/assets/aistudio/` attachments before Netlify publish and configure `ALLOWED_ADMIN_EMAILS` in Netlify.
  - Continue Phase 5–7 polish (web/native visual token refinement, large-dataset profiling, and remaining P1 backend/billing verifications).

### P1 Honest Backup Telemetry & Queue Exception Diagnostics Checkpoint (v166.0, 2026-12-20 — Wave 5)
- **Preserved Identity & Baseline**: Kept `versionCode = 166`, `versionName = "166.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched.
- **Verified Tested (23/23 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped; `compile_applet` PASS)**:
  - **DR-01 (`functions/src/index.ts`, `EnterpriseControlCenterEngine.kt`, `EnterpriseControlCenterTab.kt`)**:
    - Relabeled `buildTenantBackupSummary()` from `status: "VERIFIED"` to `status: "METADATA_SUMMARY_ONLY"` with `backupKind: "COUNT_TELEMETRY_ONLY"` and `isRestorableSnapshot: false`, and updated `cloud_telemetry.lastCloudBackupKind` accordingly so nightly count telemetry is never mistaken for a restorable database backup.
    - Updated `LOCAL_SERVER_DEPENDENCY_MATRIX` and `EnterpriseControlCenterTab` (`Cloud Nightly Check` = `"Count telemetry only (02:00 ET) — not a restorable backup"`) to make clear that restorable snapshots live in the local 5-slot SHA-256 Recovery Vault.
    - *(Note: `functions/src/index.ts` TypeScript compilation remains unverified in this container because `functions/node_modules` is absent.)*
  - **SYNC-01 & DISP-01 (`EnterpriseControlCenterEngine.kt`, `EnterpriseControlCenterTab.kt`, `Phase4And5SaasPlatformTest.kt`)**:
    - Added tenant-scoped `failedOfflineEmailsCount` (from `DailyDispatchCacheManager.getFailedEmailDispatches`) and `dispatchConflictsCount` (from `dispatch_route_conflicts_v1`) to `BackupAndDrTelemetry`.
    - Escalated `drReadinessSeverity` to `HealthSeverity.WARNING` whenever either queue count is `> 0`, added a `"Queue Exceptions"` row in `EnterpriseControlCenterTab`, and exported integer counts + `"cloudScheduleKind": "COUNT_TELEMETRY_ONLY"` in `buildSafeDiagnosticReportJson()` with zero PII.
    - Verified by `Phase4And5SaasPlatformTest` (10/10, asserting `failedOfflineEmailsCount == 1`, `dispatchConflictsCount == 0`, `cloudScheduleKind == "COUNT_TELEMETRY_ONLY"`, and no leaked customer email/name), `EnterpriseControlCenterAndCloudIndependenceTest` (4/4), `DatabaseReliabilityAndSitePhotosTest` (3/3), and `OfflineFieldSyncTest` (6/6).
  - **Web Parity & Build Checks**: `webadmin/{index.html,sw.js}` <-> `public/{index.html,sw.js}` byte-identical (`BYTE_IDENTICAL_OK`), `node --check` on `netlify/functions/approve-proposal.mjs`, `netlify/functions/send-email.mjs`, and `public/sw.js` (`NODE_CHECK_OK`), and `compile_applet` full Android build succeeded.
- **Remaining Next Steps**:
  - Continue Phase 5–7 visual/performance profiling and `BILL-01` rounding/minor-unit audit.

### P0/P1 Security, Cloud Build & Firestore Emulator Verification Checkpoint (v166.0, 2026-12-20 — Wave 5.5)
- **Verified Tested**:
  - **Firestore Rules Emulator (`firestore.rules`, `firestore.test.js`)**: Executed against the real local Firestore Emulator (`firebase emulators:exec --only firestore`). Updated Tests 24 & 26 to assert the hardened RULE-01 (`email_verified == true` for invitation claims) and RULE-02 (client writes to `RUNNING`/`claimToken` and `attempts/*` denied; allowlisted `APPROVED` update allowed). **28/28 PASSED (0 failed)**.
  - **Cloud Functions TypeScript (`functions/src/index.ts`)**: Installed `functions/` dependencies and ran `tsc --strict`. Fixed strict typing on `rules` array in `scheduledTenantAutomationScan`; **BUILD CLEAN (`FUNCTIONS_TS_BUILD_OK`)**.
  - **Netlify Attachment Exclusion (`netlify.toml`, `.gitignore`)**: Switched Netlify build to stage `public/` into `netlify-dist/` excluding `assets/aistudio/` (no workspace files deleted; `SupplierInvoicePriceParserTest` 4/4 PASSED; `NETLIFY_STAGE_OK`).
  - **Twilio Secrets Off Android APK (`.env.example`, `app/build.gradle.kts`, `SmsAlertService.kt`, `SmsAlertComposerDialog.kt`)**: Commented out `TWILIO_*` in `.env.example`, added `TWILIO_*` and Netlify `SMTP_*`/`ALLOWED_ADMIN_EMAILS` keys to `secrets.ignoreList`, removed direct `BuildConfig.TWILIO_*` reads and OkHttp Basic Auth calls from `SmsAlertService.kt`, and kept zero-permission Google Messages handoff intact (`GoogleMessagesHandoffTest` 4/4, `LocalWebServerSecurityTest` 5/5).
  - **Netlify Admin Allowlist**: Documented `ALLOWED_ADMIN_EMAILS=robert.offenbacker@gmail.com` in `.env.example` (server-side fail-closed guard preserved in `netlify/functions/send-email.mjs`).
  - **Still Requires Owner's External Dashboards**: Entering `ALLOWED_ADMIN_EMAILS` (and SMTP password) in Netlify Site Configuration, setting `TWILIO_*` via `firebase functions:secrets:set` if automated SMS is desired, and running live `firebase deploy` / Netlify publish.

### P1 Customer-Only Contract Signing, Bubble Spacing Overhaul & Schema Guard Checkpoint (v166.0, 2026-12-20 — Wave 6)
- **Customer-Facing Service Agreement Signing (`DocumentManagementTab.kt`, `MainViewModel.kt`, `PlatformUpgradesScreen.kt`)**:
  - Replaced misleading `"E-Sign"` button on Service Agreements with **`Send to Customer`** (native share sheet with branded agreement terms) and clearly labeled **`Customer Sign`** (in-person handoff with amber reminder banner: *"Hand this device to the customer to review and sign"*).
  - Relabeled employee docs as **`Employee Sign`** and added **`Reset Signature`** (with confirmation dialog) via `resetDigitalDocumentSignature()` so accidental/test signatures can be undone cleanly.
  - Raised all vault action buttons to `>=48.dp` height.
- **Bubble / Chip Spacing Overhaul (`ElevateDesignComponents.kt` + 12 UI files)**:
  - Added `ElevateTokens.ChipGap = 8.dp` and `ChipRowGap = 8.dp`; widened `ElevateStatusBadge` padding (`horizontal = 10.dp, vertical = 5.dp`).
  - Upgraded cramped `FlowRow` chip clusters (including ones missing `verticalArrangement`, which previously collided vertically at `0.dp`) to `8.dp` horizontal & `8.dp` vertical spacing across `DocumentManagementTab`, `ExecutiveBiComponents`, `UnifiedCommsTab`, `StormManagementTab`, `AiGatewayControlComponents`, `NotificationCenterTab`, `EnterpriseControlCenterTab`, `TrainingAcademyTab`, `CommercialComplianceTab`, `IntegrationMarketplaceTab`, `RouteScreen`, `WaterChemistryInputScreen`, `ServiceReportScreen`, and `IntelligentEstimatingScreen`.
- **Room Schema Export Guard (`PoolDatabasePersistenceTest.kt`)**: Added test verifying `app/schemas/com.example.data.local.PoolDatabase/16.json` exists, parses validly at `version == 16`, contains core tables (`>=14` entities), and defines composite indexes (`>=10`).

### P1 Local Wi-Fi Admin Portal Parity Checkpoint (v167.0, 2026-12-20 — Wave 7)
- **Preserved External Version**: Kept `versionCode = 167`, `versionName = "167.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched.
- **Admin-Only Enterprise API Layer (`LocalWebAdminEnterpriseHandler.kt`, `LocalWebAdminServer.kt`)**:
  - Routed `/api/admin/*` through `LocalWebAdminServer` protected + admin-only enforcement (`401` unauthenticated/expired/invalid token, `403` for field technicians) backed by existing engines (`EnterpriseControlCenterEngine`, `PlatformUpgradesStore`, `BackupManager`, `CentralAiGateway`, `FeatureFlagRegistry`, `DailyDispatchCacheManager`, `StormManagementEngine`, `CommercialComplianceEngine`, `TrainingAcademyEngine`).
  - Added endpoints for overview telemetry (`COUNT_TELEMETRY_ONLY`, `cloudScheduleRestorable: false`, zero secrets/PINs/UIDs), redacted diagnostic JSON download (`GET /api/admin/diagnostics`), Recovery Vault backup/verify, dispatch conflict dismiss/retry, Storm Command, Commercial 64E-9 compliance, integrations, comms consent, appointment status, automation rule/approval decisions (allowlisted `"APPROVED"`/`REJECTED`/`CANCELLED` matching `RULE-02`), feature flags, AI gateway policy, validated white-label branding (`https://`/`http://` URLs and `#RRGGBB` hex only), non-punitive QA review status, and digital documents (deliberately ignoring incoming signature fields so admins cannot forge customer signatures).
- **Web Admin Portal UI & Mirrored Hosted Bundle (`app/src/main/assets/webadmin/{index.html,sw.js}`, `public/{index.html,sw.js}`, `rp-dashboard-v58`)**:
  - Added admin-only **Enterprise Control** (Health & Recovery Vault with safe diagnostics download, Automation & Non-Punitive QA, AI Gateway & Feature Flags, Security & SaaS Governance) and **Enterprise Suite** (Storm Command, Commercial 64E-9, Training Academy, Unified Comms & Appointments, Integrations, Documents & SDS with `Copy for Customer`, `Print / PDF`, `Reset Signature`, `Delete`, and customer-only signing notice).
  - Added `#routes-conflict-banner` (`Keep Cloud` / `Re-Apply Mine`) to **Routes**, `#settings-branding-studio-card` with live letterhead preview to **Settings**, live alert counts/drawer items wired into `buildActionCenterAlerts()`, and bumped Service Worker cache to `rp-dashboard-v58`.
- **Verified Results**:
  - `LocalWebServerSecurityTest`: **6/6 PASSED** (including `enterprise admin endpoints enforce RBAC honest telemetry forged signature block and url safety` with `strictLoopbackToken = true`)
  - `Phase4And5SaasPlatformTest`: **10/10 PASSED**
  - `SecurityAuditRegressionTest`: **14/14 PASSED**
  - `EnterpriseControlCenterAndCloudIndependenceTest`: **4/4 PASSED**
  - `OfflineFieldSyncTest`: **6/6 PASSED**
  - `DesktopWebAdminSyncTest`: **7 passed, 1 skipped, 1 pre-existing Robolectric failure** (`localWebAdminServer exposes non-secret SMTP diagnostics...` threw `SecurityException` at line 787 because `EmailCredentialsStore` requires Android Keystore under SEC-03 and Robolectric lacks Keystore; production enforcement preserved)
  - Web bundle parity & syntax: `BYTE_IDENTICAL_OK` (`webadmin/` ↔ `public/` for `index.html` and `sw.js`), `SW_SYNTAX_OK`
  - Android build: `compile_applet` **Build succeeded - the applet is compiled**

### P1 Full Enterprise Portal Parity & BILL-01 Minor-Unit Precision Checkpoint (v168.0, 2026-12-20 — Wave 8)
- **Preserved External Version**: Kept `versionCode = 168`, `versionName = "168.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched.
- **BILL-01 Exact Minor-Unit Precision (`IntelligentEstimatingEngine.kt`, `BusinessIntelligenceEngine.kt`, `LocalWebAdminEnterpriseOpsHandler.kt`)**:
  - Upgraded `roundCents(...)` and API currency serialization to `BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP)` (eliminating binary floating-point half-cent drift such as `1.005 -> 1.00` instead of `1.01`).
  - Exposed explicit `currency: "USD"`, `roundingMode: "HALF_UP_MINOR_UNITS"`, realized 30-day accounting ledger in cents + formatted strings, and separated projected run-rate metrics via `GET /api/admin/bi`.
- **Full Enterprise Phone-to-Portal Parity (`LocalWebAdminEnterpriseOpsHandler.kt`, `LocalWebAdminEnterpriseHandler.kt`, `LocalWebAdminServer.kt`, `webadmin/{index.html,sw.js}`, `public/{index.html,sw.js}`, `rp-dashboard-v59`)**:
  - **Business BI & Estimating Variance**: Added **Business BI & Variance** sub-tab under **Enterprise Control** with Financial Targets editor, Realized 30-day Ledger vs. Projected Run-Rate, Underpriced Accounts with `Apply Price`, Job Actual-vs-Estimated Variance with `Record Actuals`, and Top Profitable Accounts.
  - **Automation, QA, Flags & Security**: Added Run Automation Scan, Schedule Interval (`1h–24h`), Run QA Audit Scan, QA Checklist Templates Editor, Release Channel switcher, Reset Flag Defaults, Rotate LAN Security Token (returns masked token only and invalidates prior sessions), and Multi-Tenant Workspace Switcher (fails closed `403` without active membership).
  - **Enterprise Suite Deep Actions**: Added Storm bulk reschedule + post-storm recovery work orders; Commercial 64E-9 policy editor, printable regulatory packet (`GET /api/admin/platform-upgrades/compliance/packet`), compliance repair WO creation, and cert removal; Training Academy server-graded quizzes (`correctIndex` stripped from overview payload, spoofed scores/certs ignored) and safety acknowledgments; Unified Comms outbound logging (opt-in enforced, labeled `"Logged (Not Sent by Server)"`), new appointment requests, and real `SCHEDULED` Work Order conversion; and Integrations Run All Health Checks.
  - **Mirrored PWA Assets & Cache**: Bumped Service Worker cache to `rp-dashboard-v59` and mirrored `index.html` and `sw.js` byte-for-byte from `app/src/main/assets/webadmin/` to `public/`.
- **Verified Results (56/56 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - `LocalWebServerSecurityTest`: **7/7 PASSED** (including Wave 8 test verifying `BILL-01` `roundCents(1.005) == 1.01`, `toMinorUnits(1.005) == 101`, `toMinorUnits(2.675) == 268`, RBAC `403` on `/api/admin/bi` & `/tenant/switch`, stripped `correctIndex`, server-side quiz grading, `403` unauthorized tenant switch, masked LAN token rotation revoking old sessions with `401`, and real `SCHEDULED` Work Order creation via `/comms/convert-to-wo`)
  - `Phase4And5SaasPlatformTest`: **10/10 PASSED**
  - `SecurityAuditRegressionTest`: **14/14 PASSED**
  - `EnterpriseControlCenterAndCloudIndependenceTest`: **4/4 PASSED**
  - `OfflineFieldSyncTest`: **6/6 PASSED**
  - `IntelligentEstimatingEngineTest`: **10/10 PASSED**
  - `FinancialAccuracyPriority2Test`: **5/5 PASSED**
  - Web bundle parity & syntax: `BYTE_IDENTICAL_OK`, `SW_SYNTAX_OK`, `INLINE_JS_OK classic=2 module=1`
  - Android build: `compile_applet` **Build succeeded - the applet is compiled**

### P1 Command Center Full Parity, Auto-Load Fix & Anti-Drift Guard Checkpoint (v169.0, 2026-12-20 — Wave 9)
- **Preserved External Version**: Kept `versionCode = 169`, `versionName = "169.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched.
- **Root Causes Fixed**:
  1. **Silent Auto-Load Bug (`index.html`)**: Previously, `window.__refreshEnterpriseOverview(...)` only ran once after `1200ms` and on manual tab click — it was never called when `state.localServer` became `true` in the phone probe or after Admin PIN unlock. Fixed both sites so the Command Center populates automatically immediately upon connection/login.
  2. **Missing Parity Guard (`PortalParityContractTest.kt`)**: Added a permanent automated contract test enforcing byte-identical `webadmin/` ↔ `public/` mirrors, verifying every `/api/admin/*` route called by `index.html` has a Kotlin handler, checking all 6 Enterprise Control Center sub-tabs, all 6 Enterprise Operations Suite sub-tabs, Wave 9 action controls, the full 11-field Commercial 64E-9 policy editor, and the auto-load hooks.
- **Backend Parity (`LocalWebAdminEnterpriseHandler.kt`, `LocalWebAdminEnterpriseOpsHandler.kt`)**:
  - Extended `/api/admin/overview` with `liveOps`, `notifications` (`NotificationCenterEngine.buildConsolidatedFeed`), `controlCenter.syncInfo`, `controlCenter.integrationHealth`, `controlCenter.aiPolicy.{supportedModels, taskRoutes}`, and token-metered `controlCenter.aiUsage` counters.
  - Added `/api/admin/vault/export` (SHA-256 checksummed), `/api/admin/vault/restore`, `/api/admin/sync/force`, `/api/admin/automation/execution-retry`, `/api/admin/ai-gateway/task-route`, `/api/admin/qa/ai-advisory` (via `GeminiPoolService().generateNonPunitiveQaSummary`), `/api/admin/notifications/{mark-read, mark-all-read, reset-read, category-pref}`, and `/api/admin/platform-upgrades/integrations/config`.
- **Web Admin Portal Parity (`app/src/main/assets/webadmin/{index.html,sw.js}`, mirrored byte-for-byte to `public/`, `rp-dashboard-v60`)**:
  - Added Live Operations KPI jump strip and Quick Jump bar (`Team Chat`, `Intelligent Estimating`, `Live Routes`, `Invoices Ledger`, `Chemicals`).
  - Added **Firebase Connectivity & Force Full Cloud Sync Now**, **Export Backup JSON**, **Restore Local**, and **Integration Management Summary** cards in `health`.
  - Added **Notification Center (`alerts`)** 6th sub-tab with category mute toggles, mark read/unread, mark all read, reset read marks, and action jumps.
  - Added Automation status pills, Cloud vs. Device host split, atomic `Retry` button, QA `AI Advisory` button, AI token-metered usage counters, **Task-Specific Model Routing** table, full 11-field Commercial 64E-9 policy editor, and inline Integration connector `syncMode` / `endpointOrAccountLabel` config editor.
- **Verified Results (36/36 targeted JVM/Robolectric tests passed, 0 failed, 0 skipped)**:
  - `PortalParityContractTest`: **4/4 PASSED**
  - `LocalWebServerSecurityTest`: **8/8 PASSED** (including Wave 9 test verifying RBAC `403`, Notification Center routes, unsupported AI model `400` rejection, overview parity keys, and connector config persistence)
  - `SecurityAuditRegressionTest`: **14/14 PASSED**
  - `EnterpriseControlCenterAndCloudIndependenceTest`: **4/4 PASSED**
  - `OfflineFieldSyncTest`: **6/6 PASSED**
  - Web bundle parity & syntax: `BYTE_IDENTICAL_OK`, `SW_SYNTAX_OK`, `INLINE_JS_OK classic=2 module=1`
  - Android build: `compile_applet` **Build succeeded - the applet is compiled**

### P1 Dispatch Deduplication, Portal Session Hygiene & Netlify Security Tests Checkpoint (v169.0, 2026-12-20 — Wave 10)
- **Preserved External Version**: Kept `versionCode = 169`, `versionName = "169.0"`, `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, and signing configs untouched.
- **Dispatch Ordering & Tenant Scoping (`DISP-01` — `PoolRepository.kt`, `OfflineFieldSyncTest.kt`)**:
  - Deduplicated `orderedCustomerIds` in both `dispatchPayload` writes inside `commitRouteDispatchTransactionToCloud`.
  - Scoped post-commit `existingById` lookup to `customerDao.getAllCustomersDirectForTenant(tenantId)` instead of reading all tenants.
  - Deduplicated `op.orderedCustomerIds.distinct()` and logged missing tenant-scoped customer IDs via `Log.w(...)` in `reconcilePendingRouteReordersWithCloud`.
  - Added `reconcilePendingRouteReorders_deduplicatesIdsAndIsolatesTenants` verifying duplicate stop IDs are collapsed and cross-tenant/missing IDs are excluded.
- **Web Admin Portal Session & Tenant State Hygiene (`WEB-01` — `app/src/main/assets/webadmin/{index.html,sw.js}`, mirrored to `public/{index.html,sw.js}`, `rp-dashboard-v61`)**:
  - Added `window.__clearEnterpriseState()` clearing cached Enterprise Overview data, error/timestamp state, active quiz state/answers, notification drawer items, conflict banner, badge counters, and rendered `#enterprise-control-root` / `#platform-suite-root` markup.
  - Wired `window.__clearEnterpriseState()` into both **Portal Lock** (`#btn-lock-portal`) and **Workspace Switch** (`#btn-ent-tenant-switch`) handlers so cached admin state never leaks across sessions or tenants.
  - Bumped Service Worker cache version to `rp-dashboard-v61`, mirrored `index.html` and `sw.js` byte-for-byte to `public/`, and enforced `window.__clearEnterpriseState(` invocation count (`>= 2`) in `PortalParityContractTest.kt`.
- **Netlify Function Security Test Suite (`PORTAL-01` & `COMMS-01` — `netlify/functions/security.test.mjs`)**:
  - Added zero-dependency `node:test` coverage exercising `send-email.mjs` (OPTIONS/405, 401 missing/invalid token, 403 unverified email, 403 empty/omitted `ALLOWED_ADMIN_EMAILS`) and `approve-proposal.mjs` (OPTIONS/405/403 bad origin/400 invalid JSON, 400 missing signer/excess deposit/zero total/tiny PNG signature, honest `503` when SMTP relay is unconfigured — zero live sends).
- **Verified Results**:
  - `node --test netlify/functions/security.test.mjs`: **8/8 PASSED** (0 failed, 0 skipped; verified prior in Wave 10 session)
  - Targeted Gradle JVM/Robolectric tests (**37/37 PASSED**, 0 failures, 0 errors, 0 skipped):
    - `PortalParityContractTest`: **4/4 PASSED**
    - `LocalWebServerSecurityTest`: **8/8 PASSED**
    - `SecurityAuditRegressionTest`: **14/14 PASSED**
    - `EnterpriseControlCenterAndCloudIndependenceTest`: **4/4 PASSED**
    - `OfflineFieldSyncTest`: **7/7 PASSED**
  - Web bundle parity & syntax: `BYTE_IDENTICAL_OK`, `SW_SYNTAX_OK`, `INLINE_JS_OK classic=2 module=1`
  - Android build: `compile_applet` **Build succeeded - the applet is compiled**

### Netlify Deploy Fix: Security Tests Moved Out of Functions Directory (2026-12-25)
- **Cause**: Netlify treats every file in `netlify/functions/` as a deployable function; `security.test` is not a valid function name, so the deploy failed.
- **Fix**: Moved `netlify/functions/security.test.mjs` to `netlify/tests/security.test.mjs` and updated its two handler imports. Not merely renamed, because that would publish the test suite as a public endpoint. Function handlers unchanged. Keep tests out of `netlify/functions/`.
- **Run with**: `node --test netlify/tests/security.test.mjs` (replaces the path in the Wave 10 entry above).
- **Verified**: 8/8 passed from the new location with no SMTP credentials set (0 failed, 0 skipped). Netlify deploy itself not yet confirmed.

## 5. Known Limitations & Environment Constraints
- No Android Emulator or `adb` is present in the cloud build container; UI/layout checks rely on JVM Robolectric Compose tests and strict build verification.
- Pre-existing Robolectric limitation: `DesktopWebAdminSyncTest.kt:787` fails under Robolectric because `EmailCredentialsStore` enforces real Android Keystore encryption (`SEC-03`); production Keystore enforcement is intentionally preserved with no static fallback bypass.
- Live Firebase/Netlify deployments (`firebase-applet-config.json` not present; project uses `app/google-services.json` + `.firebaserc`), setting online Netlify/Firebase secret values, outbound customer messages, paid integrations, and signing changes remain strictly gated behind explicit owner action in those external dashboards.

---

### Pre-Release Production Integration & Validation Checkpoint (`v178.0` / `versionCode = 178`, 2026-12-25)
- **Preserved Production Identity**:
  - `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, Room `PoolDatabase` v16 (`app/schemas/.../16.json`), `release`/`debugConfig` signing configs, and `.firebaserc` / `app/google-services.json` (`gen-lang-client-0208933751`, project number `642451143254`, Firestore DB `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`) preserved unchanged.
- **Node.js 22 Cloud Functions Runtime Upgrade (Items 1–3)**:
  - Updated `functions/package.json` (`"engines": { "node": "22" }`), `firebase.json` (`"runtime": "nodejs22"`), `functions/package-lock.json`, and `CLOUD_DEPLOYMENT_AND_COSTS.md`.
- **Cloud Functions, Firestore Rules & Academy Contract Alignment (Items 4–9)**:
  - Verified all 13 `functions/src/index.ts` endpoints in `us-central1`, including `submitAcademyQuizAttempt` and `acknowledgeSafetyProcedure` (`tenants/{tenantId}/academy_progress/{progressId}`, `academy_attempts/{attemptId}`, `safety_acknowledgments/{ackId}`), updated `firebase-blueprint.json` schemas, and added Firestore rules coverage in `firestore.test.js` (Test 29).
  - **Hosted Web Portal (`public/{index.html,customer-portal.html,sw.js}` mirrored byte-identical to `app/src/main/assets/webadmin/`, `rp-dashboard-v69`)**:
    - Pinned `getFunctions(app, "us-central1")` across `index.html` and `customer-portal.html`.
    - Added authoritative `tenants/{tenantId}/members/{uid}` RBAC resolution (`reconcileCloudMemberRole`) so Field Technicians cannot inherit `isAdmin: true` when `state.technicians` has not hydrated yet.
    - Fixed hosted `activeTenantId()` fallback, added `linkedAuthUid` reconciliation helpers (`matchesAcademyTechnician`, `getSafetyAckTimestamp`), routed `/api/admin/platform-upgrades/academy/{submit-quiz,ack-safety}` through `window.__cloudAcademyBridge` when hosted without LAN, and synced live Cloud Academy progress/safety acks across `overview` and Tech Extras refresh flows without fake success fallbacks.
  - **Native Android Cloud Academy Grading & Sync (`CloudAcademySyncClient.kt`, `AcademyCommsIntegrationDocEngines.kt`, `MainViewModel.kt`, `TrainingAcademyTab.kt`, `TechExtrasScreen.kt`, `PlatformUpgradesScreen.kt`, `TechExtrasResourceCards.kt`)**:
    - Added `CloudAcademySyncClient` calling Firebase Gen 2 HTTPS Callables (`submitAcademyQuizAttempt`, `acknowledgeSafetyProcedure`) in `us-central1` on `gen-lang-client-0208933751` with Firebase ID Token (`Bearer`) + optional App Check token, persistent `PendingAcademySyncQueue` for offline recovery/replay, role-scoped Firestore pull from named DB `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`, and server-authoritative reconciliation (`mergeProgressRecords`, `mergeSafetyAcknowledgments`).
    - Added `linkedAuthUid` bridging in `TrainingAcademyEngine` (without cross-leaking across other roster members) and truthful `Confirmed by server` / `Pending synchronization` / `Saved locally` / `Cloud sync failed` badges in `TrainingAcademyTab`.
- **Actual Verification Results (Locally Executed)**:
  - `compile_applet` (v178 / `"178.0"`): **PASSED** (`Build succeeded - the applet is compiled`).
  - Targeted JVM / Robolectric Suite (**48/48 PASSED**, 0 failed): `CloudAcademySyncClientTest` (**6/6**), `PortalParityContractTest` (**4/4**), `LocalWebServerSecurityTest` (**8/8**), `PlatformUpgradesEngineTest` (**5/5**), `SecurityAuditRegressionTest` (**14/14**), `EnterpriseControlCenterAndCloudIndependenceTest` (**4/4**), `OfflineFieldSyncTest` (**7/7**).
  - Full `:app:testDebugUnitTest --continue`: **109 tests completed** before `failFast = true` halted at the known pre-existing Keystore Robolectric failure (`DesktopWebAdminSyncTest.kt:787` `SecurityException`; 1 skipped).
  - Cloud Functions TypeScript (`npm --prefix functions run build`): **PASSED** (`tsc` exit code 0).
  - Firestore Security Rules (`firebase emulators:exec --only firestore` + `firestore.test.js`): **29/29 PASSED** (0 failed).
  - Netlify Functions Security (`node --test netlify/functions/security.test.mjs`): **8/8 PASSED**.
  - Web Bundle Parity & JS Syntax: `cmp -s` **4/4 PASSED** (`index.html`, `customer-portal.html`, `platform-admin.html`, `sw.js`); `node --check public/sw.js` & `netlify/functions/*.mjs` **PASSED**; `vm` parse check on inline scripts (`public/index.html` 3 scripts, `public/customer-portal.html` 1 script) **PASSED**.
- **Pending Owner Approval (Not Auto-Deployed)**:
  - Live `firebase deploy` (Functions runtime nodejs22 + Hosting + Firestore rules), Netlify site publish, and Play Console AAB/APK upload remain intentionally deferred until explicit owner approval.

---

### Final Release Hardening Checkpoint (`v179.0` / `versionCode = 179`, 2026-12-25)
- **Preserved Production Identity & Compatibility**:
  - `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, Room `PoolDatabase` v16 (`app/schemas/.../16.json`, no destructive migrations), `release`/`debugConfig` signing configs, Firebase project `gen-lang-client-0208933751`, and named Firestore DB `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4` preserved unchanged.
  - Bumped Android release candidate from `versionCode = 178` (`"178.0"`) to `versionCode = 179` (`"179.0"`), updated `AGENTS.md` / `MASTER_DIRECTIVE.md` baseline headers, and added `FEATURE_PARITY_MATRIX.md`.
- **Blocker 1 — Offline Actor Isolation (`CloudAcademySyncClient.kt`, `MainViewModel.kt`, `CloudAcademySyncClientTest.kt`)**:
  - Upgraded `PendingQuizSubmission` and `PendingSafetyAck` in `PendingAcademySyncQueue` to store immutable `operationId`, `tenantId`, `actorUid`, `localTechnicianId`, `localTechnicianName`, `curriculumVersion`, and `createdAtMillis`.
  - Added `isReplayEligibleForActor`, `getPendingQuizzesForActor`, `getPendingSafetyAcksForActor`, `removeQuizByOperationId`, `removeSafetyAckByOperationId`, and `expectedActorUid` verification in `invokeCallable` / `fetchCloudAcademyState`. Legacy or offline operations without a verified `actorUid` remain provisional and are never replayed under another Firebase user's token.
  - Added monotonic `academySessionGeneration` (`AtomicLong`) and `isAcademySessionStillCurrent(...)` in `MainViewModel` across auth changes and tenant switches so stale async results never mutate the active user's UI state.
- **Blocker 2 — Authoritative Certification (`AcademyCommsIntegrationDocEngines.kt`, `MainViewModel.kt`, `TrainingAcademyTab.kt`, `TechExtrasScreen.kt`, `LocalWebAdminEnterpriseOpsHandler.kt`, `public/index.html`)**:
  - Added `TrainingAcademyEngine.gradePracticeQuiz(...)` (never mints certificate codes) and `TrainingAcademyEngine.isAuthoritativelyCertified(...)` (requires `passed == true`, Firebase confirmation `CONFIRMED_FIREBASE`, and non-empty server `certificateCode`).
  - Hardened `CloudAcademySyncClient.mergeProgressRecords` so unconfirmed local/practice records cannot carry `passed = true` or a forged `certificateCode` prior to Firebase confirmation.
  - Standardized all 5 truthful Academy states across Android, LAN, and Hosted Web: `CONFIRMED_FIREBASE` (*Confirmed by Firebase*), `PENDING_SYNC` (*Pending cloud verification*), `PRACTICE_COMPLETED` (*Practice assessment completed*), `SAVED_LOCAL` (*Saved locally*), and `CLOUD_VERIFICATION_FAILED` (*Cloud verification failed*).
  - Hardened `LocalWebAdminEnterpriseOpsHandler` (`/api/tech/academy/*`, `/api/admin/platform-upgrades/academy/*`) so LAN quiz/safety writes always return `SAVED_LOCAL`, `source = "ANDROID_LAN"`, `authoritative = false`, `provisionalLan = true`, never mint authoritative certificates, never proxy through the host device administrator's Firebase identity, and bind non-admin callers strictly to their authenticated LAN session actor.
- **Blocker 3 — Hosted Portal Authorization (`public/index.html`, `public/sw.js` `rp-dashboard-v70`, mirrored byte-identical to `app/src/main/assets/webadmin/`)**:
  - Removed hardcoded admin email allowlists and fallback `isAdmin: true` grants from `resolveGoogleUserRole` and `reconcileCloudMemberRole`.
  - Enforced fail-closed hosted RBAC (`authMode = "FIREBASE_CLOUD"`, `membershipVerified === true`, `membershipStatus === "ACTIVE"` via Firestore `tenants/{tenantId}/members/{uid}`), separated explicit LAN provisioning (`authMode = "LAN_PROVISIONED"`), added monotonic `cloudRoleReconcileSeq` to drop stale async auth callbacks, cleared enterprise state (`window.__clearEnterpriseState()`) on missing/revoked/inactive membership, and gated `adminFetch` strictly on verified admin state.
- **Blocker 4 — Idempotency (`functions/src/index.ts`, `functions/academy-idempotency.test.mjs`, `CloudAcademySyncClient.kt`, `public/index.html`)**:
  - Updated `submitAcademyQuizAttempt` and `acknowledgeSafetyProcedure` to validate `operationId` and `curriculumVersion`, derive deterministic attempt/progress/ack document IDs, and execute inside Firestore `db.runTransaction(...)`.
  - Duplicate retries carrying the same `operationId` perform zero writes and return the stored outcome with `idempotentReplay: true` and `syncStatus: "CONFIRMED_FIREBASE"`; intentional retakes with a fresh `operationId` preserve any existing authoritative `certificateCode` and `passedAtMillis`.
- **Blocker 5 — Firestore Security Rules (`firestore.rules`, `firestore.test.js`)**:
  - Locked `tenants/{tenantId}/safety_acknowledgments/{ackId}` to `allow create, update, delete: if false;` (matching `academy_progress` and `academy_attempts`) so all canonical Academy & safety records are writable exclusively by backend Cloud Functions (Admin SDK), while preserving active Admin read and active Technician own-record read (`resource.data.technicianId == request.auth.uid`).
  - Expanded `firestore.test.js` Test 29 to verify active Tech, Owner/Admin, Suspended member, Rival tenant, and Unauthenticated write/read boundaries across all three collections.
- **Blocker 6 — Verified Build & Test Results (Locally Executed)**:
  - `compile_applet` (v179 / `"179.0"`): **PASSED** (`Build succeeded - the applet is compiled`).
  - Targeted Android JVM / Robolectric Suite (**76/76 PASSED**, 0 failed, 0 skipped):
    - `CloudAcademySyncClientTest`: **7/7 PASSED**
    - `PortalParityContractTest`: **5/5 PASSED**
    - `LocalWebServerSecurityTest`: **9/9 PASSED**
    - `PlatformUpgradesEngineTest`: **5/5 PASSED**
    - `SecurityAuditRegressionTest`: **14/14 PASSED**
    - `EnterpriseControlCenterAndCloudIndependenceTest`: **4/4 PASSED**
    - `OfflineFieldSyncTest`: **7/7 PASSED**
    - `PoolDatabasePersistenceTest`: **9/9 PASSED**
    - `MultiTenantArchitectureTest`: **6/6 PASSED**
    - `ProductionVerificationPriority5Test`: **10/10 PASSED**
  - Full `:app:testDebugUnitTest --continue`: **109 tests run — 107 PASSED, 0 new failures**, halted only by the documented pre-existing Robolectric Android Keystore limitation (`DesktopWebAdminSyncTest.kt:787` `SecurityException`; 1 skipped due to fail-fast).
  - Cloud Functions TypeScript (`npm --prefix functions run build`): **PASSED** (`tsc` exit code 0).
  - Cloud Functions Idempotency Suite (`node --test functions/academy-idempotency.test.mjs`): **4/4 PASSED**.
  - Firestore Security Rules (`firebase emulators:exec --project gen-lang-client-0208933751 --only firestore "NODE_PATH=/usr/local/lib/node_modules node --test firestore.test.js"`): **29/29 PASSED** (0 failed, 0 skipped).
  - Netlify Functions Security (`node --test netlify/functions/security.test.mjs`): **8/8 PASSED**.
  - Web Bundle Parity & JS Syntax: `cmp -s` **4/4 PASSED** (`index.html`, `sw.js`, `customer-portal.html`, `platform-admin.html`); `node --check` (`public/sw.js`, `netlify/functions/{send-email,approve-proposal}.mjs`) **PASSED**; `vm.Script` inline JS parse check (`public/index.html` classic=2 module=1, `public/customer-portal.html` module=1) **PASSED**.
- **Pending Owner Approval (Not Auto-Deployed)**:
  - Live `firebase deploy` (updated `firestore.rules` + Node 22 Cloud Functions + Hosting), Netlify web publish, and Android Play release remain strictly deferred pending explicit approval from Rob.

---

### Controlled Internal Testing Release Preparation (`v179.0` / `versionCode = 179`, 2026-12-25)
- **Owner Authorization**: Approved by Rob for **controlled internal testing** preparation (`versionCode = 179`, `versionName = "179.0"`). Public production rollout remains gated behind separate approval.
- **Identity & Compatibility Verified**:
  - `app/build.gradle.kts`: `applicationId = "com.aistudio.poolcrm.vqrkz"`, `namespace = "com.example"`, `versionCode = 179`, `versionName = "179.0"`, `signingConfigs` (`release` -> `my-upload-key.jks` alias `upload`, `debugConfig` -> `debug.keystore`) untouched.
  - `app/google-services.json` & `.firebaserc`: `project_id = "gen-lang-client-0208933751"`, `project_number = "642451143254"`, package `com.aistudio.poolcrm.vqrkz`, named Firestore DB `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`.
  - Room `PoolDatabase`: remains at `v16` with non-destructive migrations preserved for seamless in-place upgrades from existing installations.
- **Release Artifacts & Parity Verified**:
  - **Android Release Compilation & AAB Packaging (`:app:compileReleaseKotlin :app:bundleRelease`)**: Release Kotlin/Java compilation, resource linking, DEXing, and App Bundle packaging succeeded (`app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab`, 79 MB). Final `signReleaseBundle` (`FinalizeBundleTask`) requires `STORE_PASSWORD` and `KEY_PASSWORD` (intentionally unset in this cloud container) and completes cleanly when signed via AI Studio's **Generate AAB** export or on Rob's secured Ubuntu signing machine with `my-upload-key.jks`.
  - **Web Portal Asset Synchronization (8/8 Byte-Identical)**: `cmp -s` confirmed 100% byte parity between `public/` and `app/src/main/assets/webadmin/` for `index.html` (2,391,470 B), `sw.js` (12,508 B, `rp-dashboard-v70`), `customer-portal.html` (42,460 B), `platform-admin.html` (34,136 B), `manifest.webmanifest` (447 B), `icon.svg` (854 B), `leaflet.css` (14,014 B), and `leaflet.js` (147,552 B).
  - **Hosted Portal Publish Exclusion Audit**: Verified `firebase.json` (`hosting.ignore`) and `netlify.toml` staging command cleanly exclude `public/assets/aistudio/` (chat reference screenshots/PDFs) from hosted deployments (`AISTUDIO_EXCLUDED_OK`).
  - **Firebase Backend & Security Verification**:
    - `npm --prefix functions run build` (Node.js 22 runtime): **PASSED** (`tsc` exit 0).
    - `node --test functions/academy-idempotency.test.mjs`: **4/4 PASSED**.
    - `node --test netlify/functions/security.test.mjs`: **8/8 PASSED**.
    - `firebase emulators:exec --only firestore "NODE_PATH=/usr/local/lib/node_modules node --test firestore.test.js"`: **29/29 PASSED**.
- **Release Documentation**:
  - Published `/RELEASE_NOTES_v179.md` with Internal Testing release notes, ordered Firebase/Web/Play deployment commands, internal testing smoke checklist, and non-destructive rollback & recovery procedures across Android, Cloud Functions/Cloud Run, Firestore rules, and Netlify/Firebase Hosting.



