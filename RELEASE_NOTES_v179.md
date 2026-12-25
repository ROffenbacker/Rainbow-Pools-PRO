# Rainbow Pools CRM — Release 179.0 (Internal Testing)

**Release Candidate:** `versionCode = 179` | `versionName = "179.0"`  
**Application ID:** `com.aistudio.poolcrm.vqrkz`  
**Room Database Schema:** `v16` (backward-compatible, non-destructive migrations preserved)  
**Firebase Project:** `gen-lang-client-0208933751` (Project Number `642451143254`, Region `us-central1`)  
**Firestore Database:** `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`  
**Web Portal Service Worker:** `rp-dashboard-v70`  
**Release Track:** Google Play **Internal Testing** (controlled rollout; public production promotion requires separate owner approval)

---

## 1. Release Notes (Internal Testing — v179.0)

### Security & Multi-User Hardening
- **Strict Offline Actor Isolation:** Offline Training Academy quiz submissions and chemical safety acknowledgments now record an immutable `operationId`, `tenantId`, original Firebase `actorUid`, local technician identity, curriculum version (`v2.0`), and creation timestamp. Queued operations are strictly isolated per authenticated technician and will never replay under another signed-in user's credentials on shared devices.
- **Authoritative Cloud Certification:** Authoritative module certifications and certificate numbers (`RPTA-...`) are issued exclusively by Firebase Cloud Functions (`submitAcademyQuizAttempt`). Local and LAN quiz grading runs strictly as provisional practice (`Practice assessment completed` / `Saved locally`) until confirmed by Firebase (`Confirmed by Firebase`).
- **Fail-Closed Hosted Portal Authorization:** Hosted web portal sessions verify active company role membership against Firestore (`tenants/{tenantId}/members/{uid}`, `status == "ACTIVE"`). Client-side email allowlists and fallback admin grants have been removed; missing, suspended, or revoked memberships fail closed to non-admin status and clear cached enterprise state.
- **Zero-Trust Academy & Safety Rules:** Direct client writes (`create`, `update`, `delete`) to `academy_progress`, `academy_attempts`, and `safety_acknowledgments` are blocked across all roles, ensuring all authoritative training and safety compliance records originate strictly from verified server-side Cloud Functions.

### Reliability & Synchronization
- **Transactional Idempotency:** Retried or duplicate Academy quiz submissions and safety acknowledgments carrying the same `operationId` execute inside Firestore transactions with zero duplicate writes and preserve existing authoritative certificates across intentional retakes.
- **Truthful Sync Status Indicators:** Android native, Local Wi-Fi LAN, and Hosted Web portals consistently display five clear verification states: *Confirmed by Firebase*, *Pending cloud verification*, *Practice assessment completed*, *Saved locally*, and *Cloud verification failed*.
- **Full Web & Android Parity:** All 8 web portal assets (`index.html`, `sw.js`, `customer-portal.html`, `platform-admin.html`, `manifest.webmanifest`, `icon.svg`, `leaflet.css`, `leaflet.js`) are synchronized byte-for-byte between `public/` and `app/src/main/assets/webadmin/`.
- **Upgrade Compatibility:** Preserves all existing customer records, service history, water chemistry/LSI logs, invoices, work orders, offline drafts, and Room v16 database state on devices upgrading from v178 or earlier.

---

## 2. Exact Controlled Deployment Instructions (Internal Testing)

Execute the steps in the exact order below so backend rules and transactional functions are live before clients submit v179 requests.

### Step 1 — Pre-Deploy Verification (Local Ubuntu / CI Checkout)
```bash
# Confirm Firebase project & Node 22 runtime
node -v                               # Expect v22.x
firebase use gen-lang-client-0208933751

# Verify byte parity of bundled and hosted web assets
for f in index.html sw.js customer-portal.html platform-admin.html manifest.webmanifest icon.svg leaflet.css leaflet.js; do
  cmp -s "public/$f" "app/src/main/assets/webadmin/$f" || { echo "MISMATCH: $f"; exit 1; }
done
echo "ALL_8_WEB_ASSETS_IDENTICAL"

# Build Cloud Functions & run idempotency + rules + Netlify security tests
npm --prefix functions ci
npm --prefix functions run build
node --test functions/academy-idempotency.test.mjs
node --test netlify/functions/security.test.mjs
firebase emulators:exec --project gen-lang-client-0208933751 --only firestore \
  "NODE_PATH=/usr/local/lib/node_modules node --test firestore.test.js"
```

### Step 2 — Deploy Firebase Backend (Firestore Rules + Node.js 22 Cloud Functions)
```bash
# 1. Deploy updated Firestore security rules to the named production database
firebase deploy --project gen-lang-client-0208933751 --only firestore:rules

# 2. Deploy updated transactional Cloud Functions (Node.js 22, us-central1)
firebase deploy --project gen-lang-client-0208933751 --only functions:submitAcademyQuizAttempt,functions:acknowledgeSafetyProcedure
# (Or deploy full functions codebase if deploying all functions together:)
# firebase deploy --project gen-lang-client-0208933751 --only functions
```
Verify in Firebase Console (`gen-lang-client-0208933751`):
- `submitAcademyQuizAttempt` and `acknowledgeSafetyProcedure` show **Node.js 22** in `us-central1` with healthy status.
- Named Firestore database `ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4` shows the newly deployed `firestore.rules` timestamp.

### Step 3 — Deploy Hosted Web Portal
**Option A — Netlify (Primary Hosted Portal with SMTP & Proposal Relays):**
1. Push the release commit to the connected GitHub branch (or deploy from clean checkout via `netlify deploy --build` for Preview first, then `--prod` after smoke check).
2. Confirm Netlify build command runs cleanly:
   `rm -rf netlify-dist && mkdir -p netlify-dist && cp -a public/. netlify-dist/ && rm -rf netlify-dist/assets/aistudio`
3. Verify `assets/aistudio/` is absent from the published site and Service Worker updates to `rp-dashboard-v70`.

**Option B — Firebase Hosting (if mirrored on Firebase Hosting):**
```bash
# Preview channel first for internal testing:
firebase hosting:channel:deploy internal-v179 --project gen-lang-client-0208933751 --expires 14d
# (Promote to live Hosting channel only when ready:)
# firebase deploy --project gen-lang-client-0208933751 --only hosting
```

### Step 4 — Build Signed Release Android App Bundle (`.aab`) for Google Play Internal Testing
The existing release signing identity (`my-upload-key.jks`, key alias `upload`) is preserved in `app/build.gradle.kts`. Build the signed AAB via **either** AI Studio's built-in **Generate AAB** option (Settings menu) **or** on your secured Ubuntu release machine:

```bash
export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
export STORE_PASSWORD="<your-upload-store-password>"
export KEY_PASSWORD="<your-upload-key-password>"

bash gradlew :app:bundleRelease

# Verify output AAB & signature without exposing secrets
ls -lh app/build/outputs/bundle/release/app-release.aab
jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab | tail -n 10
```

Upload `app/build/outputs/bundle/release/app-release.aab` (`versionCode = 179`, `versionName = "179.0"`) to **Google Play Console -> Testing -> Internal testing** and paste Section 1 as the release notes.

### Step 5 — Controlled Internal Testing Smoke Checklist
Before authorizing public production promotion, verify on real internal test devices & browser:
1. **In-place upgrade** from installed v178 (or earlier) -> v179 retains all Room customers, routes, service reports, chemistry history, drafts, and login state.
2. **Offline actor switch**: Tech A completes a quiz offline -> Tech B signs in -> Tech A's pending quiz does NOT submit under Tech B -> Tech A signs back in -> syncs cleanly and receives `Confirmed by Firebase` + server certificate.
3. **Retry idempotency**: Repeat sync / double-submit produces zero duplicate Firestore `academy_attempts` documents and retains the exact original certificate code.
4. **Hosted portal RBAC**: Sign in on hosted web portal as (a) active Admin -> Enterprise Admin tabs load; (b) active Field Tech -> restricted to Technician view; (c) revoked/non-member account -> fails closed with zero admin access.
5. **Local Wi-Fi LAN portal**: Connect over local TLS -> Academy quiz shows `Saved locally` (provisional, no fake certificate); dispatch, reports, and BI routes operate normally.

---

## 3. Rollback & Recovery Plan

Because Room schema (`v16`), Firestore collection names, document IDs, and `applicationId` did not undergo any breaking schema changes, rollback is fast and non-destructive across every layer.

### 1. Android Rollback (Google Play Internal Testing)
- **Halt rollout:** In Google Play Console -> **Internal testing**, pause/halt track `179` (`179.0`).
- **Restore prior track:** Re-activate previous signed release (`178` / `178.0`) on the Internal Testing track (note: Android does not downgrade installed `versionCode = 179` devices in-place; if an emergency hotfix is needed for devices already on `179`, cherry-pick the fix onto the prior baseline and publish `versionCode = 180` signed with the same `my-upload-key.jks`).
- **Local data safety:** Room remains at `v16`; zero customer, invoice, route, or service report data is wiped during rollback.

### 2. Firebase Cloud Functions Rollback
- **Option A (Console / CLI redeploy from previous Git tag):**
  ```bash
  git checkout <v178-tag-or-commit> -- functions/
  npm --prefix functions ci && npm --prefix functions run build
  firebase deploy --project gen-lang-client-0208933751 --only functions:submitAcademyQuizAttempt,functions:acknowledgeSafetyProcedure
  ```
- **Option B (Cloud Run revision rollback in Google Cloud Console):**
  Gen 2 Cloud Functions run on Cloud Run in `us-central1`. Open **Cloud Run -> `submitacademyquizattempt` / `acknowledgesafetyprocedure` -> Revisions** and route 100% traffic back to the prior healthy revision immediately (zero rebuild time).
- **Backward compatibility:** Existing `academy_progress`, `academy_attempts`, and `safety_acknowledgments` documents remain fully readable by v178 clients (v178 and v179 normalize both `CONFIRMED_SERVER` and `CONFIRMED_FIREBASE`).

### 3. Firestore Security Rules Rollback
- In Firebase Console -> **Firestore Database (`ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4`) -> Rules -> History**, select the previous rules revision and click **Restore** (takes effect within seconds).
- *Note:* Only roll back `firestore.rules` if a legacy client unexpectedly attempts direct client-side `safety_acknowledgments` writes; both v178 and v179 already call the `acknowledgeSafetyProcedure` Cloud Function.

### 4. Hosted Web Portal Rollback
- **Netlify:** In Netlify Dashboard -> **Deploys**, click the previous known-good deploy (`rp-dashboard-v69`) and select **Publish deploy** (instant atomic rollback). Instruct testers to refresh once so the Service Worker updates cleanly.
- **Firebase Hosting:** In Firebase Console -> **Hosting -> Release history**, click **Rollback** on the previous release.

### 5. Incident Verification & Data Recovery
- Never overwrite newer field edits from older backups. If local technician recovery is needed on a device, use the existing **Health & Recovery Vault** JSON export/restore workflow (non-destructive, tenant-scoped) after verifying pending outbox state.
- Export Firestore audit collections (`tenants/{tenantId}/academy_attempts`, `academy_progress`, `safety_acknowledgments`, `automation_executions`) before any manual remediation.
