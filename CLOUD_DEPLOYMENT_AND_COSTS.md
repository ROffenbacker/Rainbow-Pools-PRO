# Rainbow Pools CRM — Cloud Independence Deployment & Operating Cost Blueprint

This document details the Phase 4 Module 2 cloud-independent architecture for **Rainbow Pools CRM**, including the complete audit of the Android-hosted `LocalWebAdminServer`, standalone web portal hosting, trusted Cloud Functions, offline Android operation, deployment requirements, and expected monthly operating costs.

---

## 1. Architecture Overview (24/7 Cloud Independence + Offline-First Android)

Rainbow Pools CRM operates across three synchronized planes so that **Web Administration, Customer Portals, and Scheduled Automations continue running 24/7 even when every Android device is powered off or offline**:

1. **Independently Hosted Web Portals (`public/` on Firebase Hosting or Netlify)**
   - `/` (`public/index.html`) — Full Desktop Web Administration Portal authenticated via Firebase Auth, backed directly by Cloud Firestore (`ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`) with IndexedDB offline persistence, and optionally accelerated by LAN Wi-Fi when on the same office network.
   - `/platform-admin` (`public/platform-admin.html`) — Zero-PII Multi-Tenant SaaS Governance Console (tenant plans, limits, announcements, immutable audit log).
   - `/portal?tenant=<tenantId>&token=<token>` (`public/customer-portal.html`) — Standalone Customer Portal powered by token-verified Cloud Functions (`getCustomerPortalSnapshot`, `submitCustomerPortalEstimateApproval`) for 24/7 service history, chemistry readings, invoices, equipment warranties, and digital signature repair approvals.

2. **Trusted Cloud Backend (`functions/src/index.ts` — Firebase Cloud Functions Gen 2)**
   - `scheduledTenantAutomationScan` (`every 60 minutes`, `America/New_York`): Evaluates active rules independently for every tenant (`INVOICE_OVERDUE`, `EQUIPMENT_WARRANTY_EXPIRING`), enforces deterministic idempotency keys and atomic lease claims, and NEVER auto-executes sensitive actions.
   - `onServiceReportAutomationTrigger`: Event-driven Firestore trigger (`tenants/{tenantId}/service_reports/{reportId}`) for high filter PSI and service alerts.
   - `authorizeAndExecuteSensitiveAutomation` & `cancelAutomationExecution`: Server-side Admin RBAC-verified executors for sensitive actions (work order creation, invoices, customer notices).
   - `scheduledNightlyCloudBackup` (`every day 02:00`, `America/New_York`) & `createCloudBackupSnapshot`: Automated and on-demand Disaster Recovery snapshots stored in `tenants/{tenantId}/cloud_backups/{snapshotId}`.
   - `dispatchCloudNotification`: Privileged SMS (Twilio), Email relay, and Technician Dispatch alerts using server-side environment secrets (`process.env`) with an immutable `notification_audit` log.
   - `publishCustomerPortalToken`, `getCustomerPortalSnapshot`, `submitCustomerPortalEstimateApproval`: Cryptographically strong 256-bit customer portal links stored strictly as SHA-256 hashes in `tenants/{tenantId}/portal_tokens/{tokenHash}` (client read/write completely denied in `firestore.rules`).
   - `getCloudHealthTelemetry`: Admin-verified live cloud health & automation breakdown endpoint for the Enterprise Control Center.

3. **Offline-First Android App (`Room v16` + Durable Sync Queues + Optional LAN Accelerator)**
   - Technicians work 100% offline in backyards with zero cellular signal; customers, service reports, chemistry readings, equipment, work orders, estimates, and photos persist immediately to local Room SQLite (`pool_database`) and durable pending sync queues (`pendingReportsCount`, `pendingPhotosCount`, `pendingEmailsCount`, `cachedDispatchStopsCount`).
   - When connectivity returns, `PoolRepository` reconciles Room with Cloud Firestore automatically.
   - `LocalWebAdminServer` remains intact as an **optional local Wi-Fi accelerator** for zero-egress high-res photo streaming, local TLS certificates, and direct phone SMS handoff when the office PC and phone share a Wi-Fi router.

---

## 2. `LocalWebAdminServer` Dependency Audit Matrix

| Local Android Server Route / Component | Original Capability | Cloud-Independent Replacement | Disposition | Works When Android Offline? |
| :--- | :--- | :--- | :--- | :---: |
| `GET/POST /api/data` & `/api/status` | Desktop Web Admin CRUD & Revision Polling | Firebase Hosting (`/index.html`) + Named Firestore DB + IndexedDB Cache | **Cloud Independent** | **Yes** |
| `GET /platform-admin` | Multi-Tenant SaaS Governance Console | Firebase Hosting (`/platform-admin.html`) + Zero-PII Firestore Rules | **Cloud Independent** | **Yes** |
| On-Device Customer Portal View | Client Service Reports, Invoices & Estimate E-Signatures | Firebase Hosting (`/portal` → `/customer-portal.html`) + `getCustomerPortalSnapshot` / `submitCustomerPortalEstimateApproval` | **Cloud Function Backed** | **Yes** |
| Android `WorkManager` (`AutomationScheduleWorker`) | Scheduled Overdue Invoice, Warranty & High-PSI Scans | `scheduledTenantAutomationScan` (hourly) + `onServiceReportAutomationTrigger` + `authorizeAndExecuteSensitiveAutomation` | **Cloud Function Backed** | **Yes** |
| `POST /api/send-bulk-email`, `/api/test-email`, `/api/send-sms`, `/api/notify-tech` | Privileged Bulk Email, SMS & Dispatch Alerts | `dispatchCloudNotification` Cloud Function (server-side Twilio/Email secrets + Admin RBAC) | **Cloud Function Backed** | **Yes** |
| `POST /api/cloud/sync-now` & Local JSON Auto-Backup | Disaster Recovery Snapshots & Sync | `scheduledNightlyCloudBackup` + `createCloudBackupSnapshot` + Room Durable Queue | **Cloud Function Backed** | **Yes** |
| `GET /api/photo`, `/api/ssl/*`, `/api/open-google-messages` | Same-Wi-Fi Photo Streaming, LAN HTTPS Cert & Carrier SMS Handoff | Preserved as Optional Local Wi-Fi Accelerator; service photos also compact-synced in Firestore reports | **Optional LAN Accelerator** | No (Optional) |

---

## 3. Cloud Deployment Requirements & Steps

### Prerequisites
- **Google Cloud / Firebase Project** upgraded to the **Blaze (Pay-as-you-go)** plan (required for Cloud Functions Gen 2, Cloud Scheduler, and outbound Twilio/Email HTTPS relays; Spark free quotas still apply every month before billing starts).
- **Named Firestore Database**: `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4` (configured in `firebase.json` and `functions/src/index.ts`).
- **Node.js 20+** and **Firebase CLI (`firebase-tools`)** authenticated with Owner/Editor permissions on the target Firebase project.

### Server-Side Environment Variables (Cloud Functions)
Configure notification relay credentials strictly on the server via Firebase Functions Secrets / environment variables (never in client code, Firestore, or `public/`):

```bash
firebase functions:secrets:set TWILIO_ACCOUNT_SID
firebase functions:secrets:set TWILIO_AUTH_TOKEN
firebase functions:secrets:set TWILIO_FROM_NUMBER
firebase functions:secrets:set CLOUD_EMAIL_RELAY_URL
firebase functions:secrets:set CLOUD_EMAIL_RELAY_TOKEN
```

### Build & Deploy Commands

```bash
# 1. Verify Firestore Security Rules against the local emulator
firebase emulators:exec --only firestore "node --test firestore.test.js"

# 2. Compile Cloud Functions TypeScript
npm --prefix functions ci
npm --prefix functions run build

# 3. Deploy Firestore Rules, Cloud Functions, and Hosted Web Portals (/, /platform-admin, /portal)
firebase deploy --only firestore:rules,functions,hosting
```

### Alternative Static Web Hosting (Netlify)
`netlify.toml` is pre-configured with `publish = "public"`, security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`), and clean SPA rewrites for `/platform-admin`, `/portal`, and `/*`. Connect the repository in Netlify to deploy an independent secondary web mirror with zero code changes.

---

## 4. Expected Monthly Operating Costs

Estimates assume Google Cloud / Firebase Blaze pricing (including monthly free-tier allowances: 50K Firestore reads/day, 20K writes/day, 1 GiB storage, 2M Cloud Functions invocations/month, 10 GB Firebase Hosting transfer/month).

| Operating Tier | Fleet Scale | Firestore (Reads, Writes, Storage & DR Backups) | Cloud Functions Gen 2 & Cloud Scheduler | Firebase Hosting & Egress | AI Gateway & SMS/Email Relays | **Estimated Monthly Total** |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **Solo / Starter** | 1–80 pools, 1 tech | $0 – $1 | $0.20 (2 Scheduler jobs) | $0 (Free tier) | $0 – $6 | **$0 – $8 / mo** |
| **Growth Fleet** | 100–350 pools, 3–5 techs | $6 – $14 | $3 – $8 | $1 – $4 | $5 – $16 (AI capped at $25/mo) | **$15 – $42 / mo** |
| **Commercial Enterprise** | 1,000+ pools, 15+ techs, multi-tenant | $25 – $70 | $12 – $30 | $8 – $20 | $20 – $65 (AI + Twilio/Email) | **$65 – $185 / mo** |

### Cost-Control Guardrails Built Into the Platform
1. **Central AI Gateway Cumulative Quotas**: Enforces per-tenant daily call limits (default `150/day`) and monthly USD spend ceilings (default `$25/mo`) using persistent cumulative counters that survive activity-log truncation.
2. **Scoped Customer Portal Queries**: `getCustomerPortalSnapshot` caps results per request (`limit(20–25)`) and serves only a single verified customer's records.
3. **Optional Local Wi-Fi Acceleration**: Keeping `LocalWebAdminServer` available for office Wi-Fi photo browsing eliminates unnecessary cloud egress when reviewing high-resolution route photos at the shop.
4. **IndexedDB & Room Caching**: Both Android (`Room`) and Desktop Web (`Firestore IndexedDB`) serve repeat reads locally, minimizing billable Firestore read operations.
