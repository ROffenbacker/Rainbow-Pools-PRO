# Rainbow Pools CRM — Feature Parity & Authority Matrix

**Release Candidate:** Version `179.0` (`versionCode = 179`)  
**Application ID:** `com.aistudio.poolcrm.vqrkz` | **Room Schema:** `v16`  
**Firebase Project:** `gen-lang-client-0208933751` | **Named Firestore DB:** `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`

This matrix documents actual, source-verified capability parity and authority boundaries across all four runtime surfaces.

---

## 1. Surface Authority & Mode Model

| Surface | Transport & Auth Boundary | Data Authority |
|---|---|---|
| **Android Native App** (`app/`) | Firebase Auth (Google Sign-In via Credential Manager) + Room v16 local durable store + Local PIN profile mode | Local durable store for offline field dispatch; Firebase Firestore & Cloud Functions authoritative for cloud sync, memberships, and Academy certifications. |
| **Local Wi-Fi Admin Portal** (`app/src/main/assets/webadmin/index.html` served by `LocalWebAdminServer.kt`) | Local HTTPS TLS + PIN-authenticated Bearer session (`authMode = "LAN_PROVISIONED"`) | Authoritative for on-device LAN Room operations when phone is online on local Wi-Fi; **provisional (`SAVED_LOCAL`, `authoritative = false`)** for Training Academy quizzes & safety acks (never proxies Admin Firebase UID or mints cloud certificates). |
| **Hosted Web Portal** (`public/index.html`, byte-identical mirror of Android asset) | Firebase Auth Google Sign-In verified strictly against Firestore `tenants/{tenantId}/members/{uid}` (`status == "ACTIVE"`, `authMode = "FIREBASE_CLOUD"`, `membershipVerified = true`) | Operates independently of the Android phone. Fails closed (`isAdmin = false`) on missing, inactive, revoked, or unreadable membership. Authoritative Academy writes go exclusively through Firebase Cloud Functions (`us-central1`). |
| **Firebase Backend** (`functions/src/index.ts`, `firestore.rules`) | Node.js 22 Gen 2 Cloud Functions + Zero-Trust Firestore Security Rules on named database | Single source of truth for tenant memberships, authoritative Academy quiz grading & certification, safety acknowledgments, server-side automation leases, portal approvals, and audit trails. |

---

## 2. Feature-by-Feature Parity Matrix

| Capability Domain | Android Native | LAN Web Admin | Hosted Web Portal | Firebase Backend | Notes & Intentional Boundaries |
|---|---|---|---|---|---|
| **Auth & RBAC** | Full (Google Sign-In + Local PIN) | Full (LAN PIN Bearer token, role-scoped endpoints) | Full (Firebase Auth + Firestore `members/{uid}` active role check, fail-closed) | Authoritative (`isActiveMember`, `isActiveTenantAdmin`, server-side Admin SDK checks) | Hosted mode has zero hardcoded email allowlists or fallback admin elevation. |
| **Multi-Tenant Isolation** | Full (`TenantContextManager`, Room `tenantId` scoping, session generation guards) | Full (session-scoped tenant, 403 on unauthorized switch) | Full (`activeTenantId`, cleared on lock/logout/switch) | Authoritative (`tenants/{tenantId}/*` rules + named DB) | Stale async auth/tenant callbacks are discarded via monotonic sequence guards. |
| **Customers, Pools, Equipment & Photos** | Full (CRUD, clickable customer links, multi-body commercial, photo attachments) | Full (CRUD, photo streaming via authorized opaque IDs) | Full (Firestore sync without phone online) | Authoritative (`tenants/{tenantId}/customers`, `pool_equipment`, etc.) | Private media is never cached publicly. |
| **Daily Dispatch, Routes & ETAs** | Full (offline route execution, drafts, stop completion, RouteOptimizer) | Full (dispatch board, live route view, reassignment) | Full (cloud dispatch view & live updates) | Authoritative (`route_stops`, `route_dispatch`) | Offline field edits persist atomically in Room before sync. |
| **Service Reports, Chemistry & LSI** | Full (`ChemicalCalculator`, LSI, dosing, water readings, email with photo attachment) | Full (report viewer, chemistry history, commercial 64E-9) | Full (cloud report history & chemistry sync) | Authoritative (`service_reports`, `water_chemistry_readings` range-validated) | Dosage formulas & LSI math remain untouched and unit-tested. |
| **Invoicing, Proposals & Customer Portal** | Full (invoices, estimates, payment tracking) | Full (invoice/proposal management, BI minor-unit metrics) | Full (cloud invoices, customer portal links) | Authoritative (`approveEstimateProposal`, `portal_approvals`, Netlify relays) | Proposal approval requires server-side token verification & atomic commit. |
| **Training Academy Quizzes & Certificates** | Full (Practice grading offline + Firebase Cloud Functions authoritative grading & sync) | Provisional Practice Only (`SAVED_LOCAL`, `authoritative = false`, no cert minted) | Full (Firebase Cloud Functions `submitAcademyQuizAttempt` directly, `CONFIRMED_FIREBASE`) | Authoritative (`submitAcademyQuizAttempt`, transactional `operationId` idempotency, server-only writes) | Local/LAN grading NEVER mints authoritative certificates or sets `passed = true`. |
| **Chemical Safety Acknowledgments** | Full (Actor-isolated offline queue + Firebase Cloud Functions confirmation) | Provisional Local Only (`SAVED_LOCAL`, `authoritative = false`) | Full (Firebase Cloud Functions `acknowledgeSafetyProcedure` directly, `CONFIRMED_FIREBASE`) | Authoritative (`acknowledgeSafetyProcedure`, transactional idempotency, `firestore.rules` denies all client writes) | Direct client writes to `safety_acknowledgments`, `academy_progress`, and `academy_attempts` are blocked for all roles (including Owners). |
| **Offline Sync Queue & Actor Isolation** | Full (`PendingAcademySyncQueue` stores immutable `operationId`, `tenantId`, `actorUid`, `localTechnicianId`, `curriculumVersion`, `createdAtMillis`) | N/A (LAN direct to local Room) | N/A (Online Firebase callable with double-submit guard & `operationId`) | Idempotent replay handling (`idempotentReplay: true`, zero duplicate writes) | Pending ops never replay under another Firebase UID; unverified offline entries stay provisional. |
| **Enterprise Control Center & Ops Suite** | Full (6 Control Center tabs + 6 Ops Suite tabs + Tech Extras Hub) | Full (all 12 sub-tabs byte-mirrored from `public/index.html`) | Full (all 12 sub-tabs, cloud-backed) | Authoritative (scheduled automation leases, cloud backups telemetry, AI policy) | Enforced by `PortalParityContractTest.kt` byte-parity and endpoint coverage checks. |
| **Notifications & Email Delivery** | Full (Native SMS composer, Notification Center, SMTP outbox relay) | Full (Notification Center mark-read/mute/reset) | Full (Notification Center + Netlify/Cloud Functions relay) | Authoritative (`notification_audit`, `email_outbox` rules) | Provider acceptance vs. delivery states remain distinct; no simulated sends. |

---

## 3. Academy Sync & Verification Status Vocabulary

All surfaces (`Android`, `LAN Web`, `Hosted Web`, `Cloud Functions`) use the following truthful status model:

| Canonical Code | User-Facing Label | Authoritative Certified? |
|---|---|---|
| `CONFIRMED_FIREBASE` | Confirmed by Firebase | **Yes** (only when `passed == true` AND non-empty server `certificateCode`) |
| `PENDING_SYNC` | Pending cloud verification | No |
| `PRACTICE_COMPLETED` | Practice assessment completed | No |
| `SAVED_LOCAL` | Saved locally | No |
| `CLOUD_VERIFICATION_FAILED` | Cloud verification failed | No |

*(Legacy `CONFIRMED_SERVER` records from earlier versions are automatically normalized to `CONFIRMED_FIREBASE` on read.)*
