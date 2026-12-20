# AGENTS.md — Rainbow Pools CRM engineering constitution
## Applies to every AI Studio / coding agent session at repository root
Baseline: version 165.0, app ID com.aistudio.poolcrm.vqrkz. This is an operational rulebook, not a feature request. Read MASTER_DIRECTIVE.md and existing PROJECT_ELEVATE.md before work. The current repository is authoritative; recheck stale findings and never undo improvements already implemented. Human owner Rob approves live and irreversible actions.

## 1. Prime directives
- Evolve the existing native Android app, local Wi-Fi admin portal, hosted web admin, customer portal and cloud independence together. Preserve production workflows, data, identity, installations and signed release compatibility.
- Priorities: data integrity and tenant privacy > reliable dispatch/offline > truthful financial and communication states > UX polish > new features.
- Use existing architecture and components first. No parallel databases, route engines, notification systems, design systems or AI gateways. No whole-project rewrite or framework migration unless evidence and owner approval justify it.
- Inspect source before editing; identify actual call sites, contracts, role and tenant scope, affected tests. Make small reviewable patches and checkpoints; do not overwrite unrelated work.
- Never claim implementation/test/deployment success without evidence. If blocked, explain exact prerequisite, continue only safe work.

## 2. Source map (paths from root)
| Responsibility | Source of truth / extensions |
|---|---|
| Android shell | app/src/main/java/com/example/ui/MainScreen.kt, MainViewModel.kt, screens/, components/, theme/ |
| Domain/data | data/repository/PoolRepository.kt, other repositories, data/model/, data/local/PoolDatabase.kt and DAOs (under app/src/main/java/com/example/) |
| Local web | util/LocalWebAdminServer.kt, LocalSslCertificateManager.kt; service/LocalWebServerService.kt |
| Web assets | public/index.html, app/src/main/assets/webadmin/index.html (mirror); corresponding sw.js, manifest, icons; public/customer-portal.html, platform-admin.html |
| Backend | firestore.rules, firestore.test.js, firebase.json, functions/src/index.ts, functions/package.json, netlify/functions/send-email.mjs, approve-proposal.mjs, netlify.toml |
| Critical utilities | TenantContextManager, TenantFirestoreRouter, DailyDispatchCacheManager, ServiceDraftManager, SyncTimestampPolicy, RouteOptimizer, RouteEtaService, CredentialHasher, EmailCredentialsStore, NotificationHelper, SmsAlertService, CentralAiGateway, SubscriptionEntitlementEvaluator, EnterpriseControlCenterEngine, FeatureFlagRegistry |
| Engineering status | PROJECT_ELEVATE.md, MASTER_DIRECTIVE.md; existing CLOUD_DEPLOYMENT_AND_COSTS.md and HYDROGEN_REVIEW_BUNDLE.md are context but may be historical |

Kotlin file paths in rows without full prefix are under app/src/main/java/com/example/. Consult actual source.

## 3. Preservation checklist — never break
- applicationId, installed data, signing configuration, release upgrades (no key replacement, no unapproved SDK bump).
- Local-only mode without Google login, local Wi-Fi TLS pairing, offline technician route, verified Firebase sync and hosted operation without phone online where actually supported.
- All existing customer history, equipment, service reports/photos, LSI/chemistry, commercial bodies, inventory, invoices, payments, proposals, repair orders, schedule/history, notifications, chat, AI, QA, automation, profitability, branding and platform controls.
- Version 16 migration paths and no destructive migration fallback. Preserve draft autosave; avoid resetting unsynced data. Keep waterReadingMatchesRemote, canonicalSyncSignature, quota breaker, tombstone protections, route revisions and lease/idempotency mechanisms. Improve them in place; write regression before refactor.
- Existing white-label defaults and founding local legacy adapter. Do not assume Rainbow Pools identity should leak to other tenants.

## 4. Required tenant and identity contracts
Every operation that accesses business data must have explicit immutable scope: validated tenant ID, authenticated actor UID or explicitly provisioned local actor, role/capabilities, and session generation. No blank tenant silently becomes founding tenant on cloud/security boundaries. UI role/feature flags/SharedPreferences do not authorize access. Server checks active membership, actor, entity ownership and assignment/field permission. Fail closed on missing/revoked/error. Local-only provisioning distinct from cloud membership.
- DAO queries/mutations by tenant + record ID; no unrestricted list or delete except explicitly authorized migration/legacy adapter. Enforce composite uniqueness when needed. Capture scope at enqueue and validate on replay; never re-read mutable active tenant to execute previous user's operation.
- On account or tenant switch cancel old listeners/jobs as appropriate, clear old view/cache/session state, and prevent late results from updating current UI. Test reused identifiers and switch mid-sync.
- Server-owned entitlements, memberships, automation state, audit and payment confirmation. Field technician only authorized tasks and permitted fields; customer only permitted projection; platform admin only metadata by default. Owner role delegation and invitation redemption bounded, atomic, single-use, verified, revocable.
- Firestore default deny; no permissive wildcard or fallback on errors. Check ACTIVE in every admin/role check. Validate field schema, immutable IDs, timestamps, allowed transitions, numeric ranges, nested secrets. Admin SDK bypasses rules: every function independently authorizes actual tenant and action. Named database everywhere; test emulator only.

## 5. Local server and browser security
No protected action or private media without authenticated authorized session, regardless of loopback or LAN. Default-deny method/path policy, explicit public health/bootstrap fields only. No arbitrary file/content URI resolver; use authorized opaque photo IDs and bounded approved storage. No public caching of private media. TLS with trusted onboarding; no instructions to disable verification. Rotate/revoke tenant/user sessions; rate-limit auth; verify Host/Origin, content length, allowed methods and safe response headers. Keep LAN service local, no public exposure or router forwarding.
Browser: never persist privileged secrets, URL tokens or private customer records in public caches. Purge scoped state at logout. Use safe DOM APIs/contextual escaping, validated external URLs and safe file names. One canonical admin HTML/web build source, mirror deterministically into native; enforce byte parity and service-worker update test. Hosted customer and platform-admin remain separate clients. Audit public/ for sensitive screenshots, PDFs, bills, customer data and keys before publish; reference material belongs outside deploy directory.

## 6. Data preservation and sync
Room is durable local store; local mutation + transactional outbox event must commit before showing locally saved. No destructive migration, downgrades, data clearing, schema export omission in new migration work or automatic restore overwrites. Export/test schema paths. Use stable IDs (tenant + entity + operation; date + tech ID for dispatch), event idempotency, monotonic revisions/server timestamps, scoped tombstones. Keep failed/conflicted operations and display actionable recovery. No silent truncation or mapNotNull loss of expected IDs. Service report, completed stop, inventory ledger and event deduplicate under retries; commercial body records never merged incorrectly.
- Distinguish local saved, pending, cloud confirmed, retrying, conflict, terminal error, unknown. A socket or Wi-Fi connection is not cloud confirmation. Provider accepted ≠ delivered; absent record ≠ sent. Never report worker success as all records synced without checking persisted queue.
- Maintain no-op sync convergence by normalized content comparison; no echo writes; honor Firestore quota cooldown and bounded exponential retry. Use server timestamp policies and reconcile only explicit local changes. Prevent local/cloud dual executor duplication; stable idempotency key and lease fencing.
- Verify backup with restorable records/assets, hashes and restore rehearsal; counts-only summary is telemetry, not backup. Never restore over newer pending edits. Legacy founding path cutover/dual-write must be dry-run, content verified and approved.

## 7. Notifications, portal approvals and payments
Reuse existing native SMS/Google Messages composer, direct SMTP integration where safe, trusted Cloud Functions and Netlify relays; identify actual Notify integration before changes. Transport adapter requires tenant, actor, authorized recipient record, consent/config, event ID, channel and state. Store privileged provider keys only trusted-side, no BuildConfig/JS/export/logs. Keystore unavailable => secure error, never reversible encoding fallback. No real sends in tests. Native composer opened is not sent. Provider acceptance is not delivery; verified callbacks/reconciliation needed. No automatic retry of ambiguous send without dedupe/reconciliation.
Customer portal: token scoped to tenant/customer with expiry, revocation, rate limit and no sensitive cache or logs. Customer DTO explicitly enumerated; never return internal technician notes, gate codes or margin. Proposal is authoritative server estimate version, exact amounts/currency/terms and signature; verify scope/state and commit approval plus audit atomically with idempotency. A URL payload, localStorage, client digest or email is not a verified approval. No success if server fails; preserve draft/retry. Payment status only verified server-side provider event, never checkout link/click. Test synthetic recipients and amounts. No changes to real invoice/dosage/route or sending messages through AI without human validation.

## 8. Pool-domain correctness
Preserve ChemicalCalculator, LSI, unit/concentration conversions, commercial multi-body and telemetry boundaries. Test known readings and product units with existing fixtures; distinguish measured vs computed vs AI. No dosage formula or regulatory claims changed without qualified validation. Never deduct chemical inventory twice or silently change historical service records. Financial calculations exact minor units, explicit currency/rounding, realized vs forecast, immutable approved proposal revision. Use human-confirmed AI suggestions and minimize personal data. Reuse CentralAiGateway, budgets and existing validation.

## 9. Product design rules
Extend existing Material 3 Theme/Type/Shapes, ElevateDesignComponents and web CSS tokens. Use consistent original enterprise brand, light/dark/Sun Glare and per-company overrides; accessible contrast, typography and density. No clutter/decorative numbers, excessive gradients or mock stats. Each metric must use real data, date range and freshness, drill-down where useful. Maintain fast outdoor workflow (large touch targets, high contrast, drafts, low typing), field route/day progress, mobile-safe layout and desktop keyboard/filters. Loading, empty, error, offline, pending, conflict and success are explicit. Preserve reduced motion, font scale and screenreader/keyboard support. Test on 360dp phone, tablet landscape, 1280/1920 desktop and two brands. No feature hidden only to solve layout issue.

## 10. Implementation workflow (mandatory)
1. Read directive + status; inspect actual current source; name one scope/finding, risks, impacted files and tests.
2. Create recoverable checkpoint; ensure authorized backup for data changes. Don't overwrite other edits.
3. Reproduce bug with synthetic fixture/negative test; implement narrow compatible patch; use existing methods and adapters.
4. Run focused tests, build/lint, full relevant regression; check both interfaces and cloud when applicable. Never weaken checks to make tests green. No production Firebase in tests.
5. Verify acceptance criteria, note metrics/screenshots where relevant, document limitations and update PROJECT_ELEVATE.md. If environment can't run tests mark implemented unverified, not fixed.
6. Report exact changed files/symbols, test results (pass/fail/skipped), migration/security impact, checkpoint, outstanding risks and next bounded task. Continue safe work only within agreed phase.

## 11. Commands and release gates
Use existing Gradle wrapper; Linux export may need bash gradlew. Suggested:
- bash gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
- bash gradlew :app:connectedDebugAndroidTest (approved emulator/device)
- npm run build in functions with installed locked dependencies; node --check on Netlify mjs and service worker.
- firestore.test.js on isolated emulator with named database and proper dev dependencies; add function/Netlify unit and integration harness. Do not assume historical log claims are test results.
- cmp public/index.html app/src/main/assets/webadmin/index.html; cmp public/sw.js app/src/main/assets/webadmin/sw.js
- Use synthetic A/B tenants, role matrix, 22 stop route, 100/500/1000 accounts; concurrency, offline/reconnect/restart, quota, duplicate messages, process death, security photo/approval, migrations, restore. Report actual timing not guessed performance.
- Release requires P0 findings addressed + tested, signed upgrade staging, real device/browser smoke and owner approval. Ratchet lint gate, freeze dependency versions; no silent versionCode/signing changes.

## 12. Stop and ask Rob before
Live cloud deploy/rules/hosting/config, enabling public access, real sends/payments/subscriptions, paid external services or increased spend, signing key changes/rotation, auth migration or lockout risk, destructive operations, tenant cutover, restore over live data, irreversible source changes or chemical formula changes. Explain risk and proposed rollback. NEVER expose credentials in report or use live customer data in testing. Preserve original ZIP. A local checkpoint is not authorization to deploy.

## 13. Definition of done
All acceptance tests for change pass or clearly marked blocked; no regressions, no new unsafe defaults, no fabricated data/success; source remains maintainable. Actual behavior tested on relevant surfaces, including LAN/hosted/native as appropriate. Update log and document exact remaining work. A code change without verification is not a successful release.

**Session starter:** “Read AGENTS.md, MASTER_DIRECTIVE.md and PROJECT_ELEVATE.md. Confirm the actual baseline. Implement only the next approved safe phase task, preserving all current behavior. Create a recoverable checkpoint, run relevant tests, document evidence and stop before any production-sensitive operation.”
