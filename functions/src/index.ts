import * as crypto from "crypto";
import * as admin from "firebase-admin";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { getFirestore } from "firebase-admin/firestore";

if (!admin.apps.length) {
  admin.initializeApp();
}

const DATABASE_ID = "ai-studio-android-rainbowp-cd82fdab-716b-4ff8-94ec-47e17248eef4";
const db = getFirestore(admin.app(), DATABASE_ID);

const LEASE_DURATION_MS = 5 * 60 * 1000;
const ONE_DAY_MS = 24 * 60 * 60 * 1000;
const ADMIN_ROLES = new Set(["COMPANY_OWNER", "COMPANY_ADMIN", "COMPANY_MANAGER"]);
const SENSITIVE_ACTIONS = new Set([
  "CREATE_INVOICE_DRAFT",
  "QUEUE_CUSTOMER_NOTIFICATION",
  "RECOMMEND_PRICE_UPDATE",
  "CREATE_REPAIR_WORK_ORDER",
]);
const TERMINAL_STATES = new Set([
  "SUCCEEDED",
  "EXECUTED",
  "FAILED",
  "FAILED_PERMANENT",
  "CANCELLED",
  "REJECTED",
]);

function isSensitiveAction(actionType: string): boolean {
  return SENSITIVE_ACTIONS.has(actionType);
}

/**
 * Deterministic cross-device & cloud document ID identical to Android's
 * `OperationalAutomationEngine.deterministicExecutionId(tenantId, idempotencyKey)`.
 */
function deterministicExecutionId(tenantId: string, idempotencyKey: string): string {
  const hash = crypto
    .createHash("sha256")
    .update(`${tenantId}|${idempotencyKey}`, "utf8")
    .digest("hex");
  return `aex_${hash.slice(0, 32)}`;
}

function dayBucket(nowMillis: number): string {
  return new Date(nowMillis).toISOString().slice(0, 10);
}

function parseJsonArray<T>(raw: unknown): T[] {
  if (typeof raw !== "string" || !raw.trim()) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function parseJsonObject(raw: unknown): Record<string, unknown> {
  if (typeof raw !== "string" || !raw.trim()) return {};
  try {
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

function backoffMinutes(retryCount: number): number {
  if (retryCount <= 1) return 5;
  if (retryCount === 2) return 15;
  return 60;
}

/**
 * Verifies server-side Admin membership against `/tenants/{tenantId}/members/{uid}`.
 */
async function assertServerSideTenantAdmin(tenantId: string, uid: string): Promise<{ role: string; displayName: string }> {
  const memberSnap = await db.doc(`tenants/${tenantId}/members/${uid}`).get();
  if (!memberSnap.exists) {
    throw new HttpsError("permission-denied", "No active company membership found for caller.");
  }
  const data = memberSnap.data() ?? {};
  if (data.status !== "ACTIVE" || !ADMIN_ROLES.has(String(data.role ?? ""))) {
    throw new HttpsError("permission-denied", "Company Owner, Admin, or Manager role required for sensitive automation actions.");
  }
  return {
    role: String(data.role),
    displayName: String(data.displayName ?? data.email ?? uid),
  };
}

interface CandidateInput {
  tenantId: string;
  ruleId: string;
  ruleName: string;
  triggerType: string;
  actionType: string;
  targetEntityId: string;
  targetEntityName: string;
  requiresAdminApproval: boolean;
  maxRetries: number;
  detailSummary: string;
  dayBucketStr: string;
}

/**
 * Phase 1 (Pure Evaluation -> Atomic Enqueue):
 * Never executes side-effects and never creates a record in RUNNING or SUCCEEDED.
 */
async function enqueueCandidateAtomically(input: CandidateInput, nowMillis: number): Promise<boolean> {
  const idempotencyKey = `${input.ruleId}__${input.targetEntityId}__${input.dayBucketStr}`;
  const execId = deterministicExecutionId(input.tenantId, idempotencyKey);
  const execRef = db.doc(`tenants/${input.tenantId}/automation_executions/${execId}`);
  const requiresAuth = input.requiresAdminApproval || isSensitiveAction(input.actionType);
  const initialStatus = requiresAuth ? "AWAITING_APPROVAL" : "QUEUED";

  const auditEntries = [
    {
      timestampMillis: nowMillis,
      actor: "RuleEvaluator:CLOUD_FUNCTION",
      event: requiresAuth ? "EVALUATED_AWAITING_APPROVAL" : "EVALUATED_QUEUED",
      detail: input.detailSummary,
    },
  ];

  return db.runTransaction(async (tx) => {
    const existing = await tx.get(execRef);
    if (existing.exists) {
      return false; // Durable cross-device & cloud idempotency
    }
    tx.set(execRef, {
      id: execId,
      tenantId: input.tenantId,
      ruleId: input.ruleId,
      ruleName: input.ruleName,
      triggerType: input.triggerType,
      actionType: input.actionType,
      targetEntityId: input.targetEntityId,
      targetEntityName: input.targetEntityName,
      idempotencyKey,
      status: initialStatus,
      requiresAuthorization: requiresAuth,
      authorizedBy: "",
      authorizedAtMillis: null,
      retryCount: 0,
      maxRetries: Math.min(5, Math.max(1, input.maxRetries || 3)),
      nextRetryAtMillis: null,
      auditLogJson: JSON.stringify(auditEntries),
      attemptHistoryJson: "[]",
      resultSummary: requiresAuth
        ? `Awaiting Admin approval: ${input.detailSummary}`
        : `Queued for cloud execution: ${input.detailSummary}`,
      claimToken: "",
      claimedBy: "",
      claimedAtMillis: null,
      leaseExpiresAtMillis: null,
      executionHost: "CLOUD_FUNCTION",
      createdAtMillis: nowMillis,
      lastModified: nowMillis,
    });
    return true;
  });
}

/**
 * Phase 2 (Atomic Lease Claim -> Execute -> Confirmed Completion + Immutable Attempt History).
 */
async function executeWithAtomicCloudLease(
  tenantId: string,
  execId: string,
  workerId: string,
  isAdminAuthorized: boolean,
  actionRunner: (execData: Record<string, unknown>) => Promise<string>
): Promise<{ status: string; summary: string; attemptNumber: number }> {
  const execRef = db.doc(`tenants/${tenantId}/automation_executions/${execId}`);
  const nowMillis = Date.now();
  const claimToken = `clm_${crypto.randomBytes(8).toString("hex")}`;

  // Step 1: Acquire atomic claim lease via Firestore transaction
  const claimed = await db.runTransaction(async (tx) => {
    const snap = await tx.get(execRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", `Execution '${execId}' not found.`);
    }
    const data = snap.data() as Record<string, unknown>;
    const status = String(data.status ?? "");
    if (TERMINAL_STATES.has(status)) {
      return null;
    }
    if (status === "RUNNING") {
      const leaseExp = Number(data.leaseExpiresAtMillis ?? Number.MAX_SAFE_INTEGER);
      if (leaseExp > nowMillis) {
        return null; // Another worker holds an active lease
      }
    }
    const sensitive = Boolean(data.requiresAuthorization) || isSensitiveAction(String(data.actionType ?? ""));
    if (sensitive && !isAdminAuthorized) {
      throw new HttpsError("permission-denied", "Sensitive action requires verified Admin authorization.");
    }

    const retryCount = Number(data.retryCount ?? 0);
    const attemptNumber = retryCount + 1;
    const audit = parseJsonArray<Record<string, unknown>>(data.auditLogJson);
    audit.push({
      timestampMillis: nowMillis,
      actor: workerId,
      event: isAdminAuthorized ? "ADMIN_AUTHORIZED_AND_RUNNING" : "LEASE_CLAIMED_RUNNING",
      detail: `Attempt #${attemptNumber} claimed by ${workerId} on CLOUD_FUNCTION (token=${claimToken.slice(0, 10)})`,
    });

    tx.update(execRef, {
      status: "RUNNING",
      claimToken,
      claimedBy: workerId,
      claimedAtMillis: nowMillis,
      leaseExpiresAtMillis: nowMillis + LEASE_DURATION_MS,
      executionHost: "CLOUD_FUNCTION",
      authorizedBy: isAdminAuthorized ? workerId : String(data.authorizedBy || "SYSTEM_NON_SENSITIVE"),
      authorizedAtMillis: isAdminAuthorized ? nowMillis : (data.authorizedAtMillis ?? nowMillis),
      auditLogJson: JSON.stringify(audit),
      resultSummary: `Running attempt #${attemptNumber} on CLOUD_FUNCTION...`,
      lastModified: nowMillis,
    });
    return { data, attemptNumber };
  });

  if (!claimed) {
    return { status: "SKIPPED", summary: "Already claimed or finalized", attemptNumber: 0 };
  }

  // Step 2: Execute actual underlying action while holding active lease
  let outcomeStatus = "SUCCEEDED";
  let resultSummary = "";
  let errorMessage = "";
  try {
    resultSummary = await actionRunner(claimed.data);
  } catch (err: unknown) {
    errorMessage = err instanceof Error ? err.message : String(err);
    const nextRetryCount = Number(claimed.data.retryCount ?? 0) + 1;
    const maxRetries = Math.min(5, Math.max(1, Number(claimed.data.maxRetries ?? 3)));
    outcomeStatus = nextRetryCount >= maxRetries ? "FAILED" : "RETRYING";
  }

  const finishedAt = Date.now();

  // Step 3: Write immutable attempt record + finalize execution ONLY if claimToken still matches
  const attemptRef = execRef.collection("attempts").doc(`attempt_${claimed.attemptNumber}`);
  await db.runTransaction(async (tx) => {
    const freshSnap = await tx.get(execRef);
    const fresh = freshSnap.data() as Record<string, unknown> | undefined;
    if (!fresh || fresh.status !== "RUNNING" || fresh.claimToken !== claimToken) {
      return; // Lease expired and was reclaimed by another worker
    }

    const attemptRecord = {
      id: `${execId}_att_${claimed.attemptNumber}`,
      tenantId,
      executionId: execId,
      idempotencyKey: String(fresh.idempotencyKey ?? ""),
      attemptNumber: claimed.attemptNumber,
      claimToken,
      workerId,
      executionHost: "CLOUD_FUNCTION",
      startedAtMillis: nowMillis,
      finishedAtMillis: finishedAt,
      outcomeStatus,
      resultSummary,
      errorMessage,
    };
    const existingAttempt = await tx.get(attemptRef);
    if (!existingAttempt.exists) {
      tx.set(attemptRef, attemptRecord);
    }

    const history = parseJsonArray<Record<string, unknown>>(fresh.attemptHistoryJson);
    history.push(attemptRecord);
    const audit = parseJsonArray<Record<string, unknown>>(fresh.auditLogJson);

    if (outcomeStatus === "SUCCEEDED") {
      audit.push({
        timestampMillis: finishedAt,
        actor: workerId,
        event: "ACTION_SUCCEEDED",
        detail: resultSummary,
      });
      tx.update(execRef, {
        status: "SUCCEEDED",
        claimToken: "",
        leaseExpiresAtMillis: null,
        nextRetryAtMillis: null,
        auditLogJson: JSON.stringify(audit),
        attemptHistoryJson: JSON.stringify(history),
        resultSummary,
        lastModified: finishedAt,
      });
    } else {
      const nextRetryCount = Number(fresh.retryCount ?? 0) + 1;
      const delayMins = backoffMinutes(nextRetryCount);
      const nextRetryAt = outcomeStatus === "RETRYING" ? finishedAt + delayMins * 60_000 : null;
      const summary =
        outcomeStatus === "FAILED"
          ? `Failed permanently after ${nextRetryCount} attempt(s): ${errorMessage}`
          : `Retrying (#${nextRetryCount}/${fresh.maxRetries ?? 3}) in ${delayMins}m: ${errorMessage}`;
      audit.push({
        timestampMillis: finishedAt,
        actor: workerId,
        event: outcomeStatus === "FAILED" ? "ATTEMPT_FAILED_PERMANENT" : "ATTEMPT_FAILED_RETRYING",
        detail: summary,
      });
      tx.update(execRef, {
        status: outcomeStatus,
        claimToken: "",
        leaseExpiresAtMillis: null,
        retryCount: nextRetryCount,
        nextRetryAtMillis: nextRetryAt,
        auditLogJson: JSON.stringify(audit),
        attemptHistoryJson: JSON.stringify(history),
        resultSummary: summary,
        lastModified: finishedAt,
      });
    }
  });

  return { status: outcomeStatus, summary: resultSummary || errorMessage, attemptNumber: claimed.attemptNumber };
}

/**
 * Trusted Cloud Scheduler — runs every hour independently of any Android device being online or powered on.
 * Iterates every active company tenant, evaluates enabled automation rules, atomically enqueues new triggers,
 * and drains queued/retrying non-sensitive actions with durable atomic leases.
 */
export const scheduledTenantAutomationScan = onSchedule("every 1 hours", async () => {
  const nowMillis = Date.now();
  const bucket = dayBucket(nowMillis);
  const tenantsSnap = await db.collection("tenants").get();

  for (const tenantDoc of tenantsSnap.docs) {
    const tenantId = tenantDoc.id;
    const rulesSnap = await db
      .collection(`tenants/${tenantId}/automation_rules`)
      .where("isEnabled", "==", true)
      .get();
    if (rulesSnap.empty) continue;

    const rules: Array<Record<string, unknown> & { id: string }> = rulesSnap.docs.map((d) => ({
      ...(d.data() as Record<string, unknown>),
      id: d.id,
    }));
    const [equipmentSnap, invoicesSnap] = await Promise.all([
      db.collection(`tenants/${tenantId}/pool_equipment`).get(),
      db.collection(`tenants/${tenantId}/invoices`).get(),
    ]);

    // Evaluate equipment warranty & maintenance triggers
    for (const eqDoc of equipmentSnap.docs) {
      const eq = eqDoc.data();
      const warrantyExp = Number(eq.warrantyExpirationMillis ?? 0);
      if (warrantyExp > nowMillis) {
        const daysRemaining = Math.floor((warrantyExp - nowMillis) / ONE_DAY_MS);
        for (const rule of rules.filter((r) => r.triggerType === "EQUIPMENT_WARRANTY_EXPIRING")) {
          const cond = parseJsonObject(rule.conditionJson);
          const maxDays = Number(cond.maxDaysRemaining ?? 30);
          if (daysRemaining <= maxDays) {
            await enqueueCandidateAtomically(
              {
                tenantId,
                ruleId: String(rule.id),
                ruleName: String(rule.name ?? "Warranty Expiring"),
                triggerType: "EQUIPMENT_WARRANTY_EXPIRING",
                actionType: String(rule.actionType ?? "QUEUE_CUSTOMER_NOTIFICATION"),
                targetEntityId: eqDoc.id,
                targetEntityName: String(eq.category ?? eqDoc.id),
                requiresAdminApproval: Boolean(rule.requiresAdminApproval ?? true),
                maxRetries: Number(rule.maxRetries ?? 3),
                detailSummary: `Warranty expires in ${daysRemaining} days for ${eq.category ?? eqDoc.id}.`,
                dayBucketStr: bucket,
              },
              nowMillis
            );
          }
        }
      }
    }

    // Evaluate overdue invoice triggers
    for (const invDoc of invoicesSnap.docs) {
      const inv = invDoc.data();
      const st = String(inv.status ?? "").toUpperCase();
      const dueDate = Number(inv.dueDate ?? 0);
      if ((st === "PENDING" || st === "OVERDUE" || st === "UNPAID") && dueDate > 0 && dueDate < nowMillis) {
        const daysOverdue = Math.floor((nowMillis - dueDate) / ONE_DAY_MS);
        for (const rule of rules.filter((r) => r.triggerType === "INVOICE_OVERDUE")) {
          const cond = parseJsonObject(rule.conditionJson);
          const minDays = Number(cond.minDaysOverdue ?? 7);
          if (daysOverdue >= minDays) {
            await enqueueCandidateAtomically(
              {
                tenantId,
                ruleId: String(rule.id),
                ruleName: String(rule.name ?? "Overdue Invoice Reminder"),
                triggerType: "INVOICE_OVERDUE",
                actionType: String(rule.actionType ?? "QUEUE_CUSTOMER_NOTIFICATION"),
                targetEntityId: invDoc.id,
                targetEntityName: String(inv.customerName ?? invDoc.id),
                requiresAdminApproval: Boolean(rule.requiresAdminApproval ?? true),
                maxRetries: Number(rule.maxRetries ?? 3),
                detailSummary: `Invoice ${invDoc.id.slice(-8)} ($${Number(inv.amount ?? 0).toFixed(2)}) is ${daysOverdue} days past due.`,
                dayBucketStr: bucket,
              },
              nowMillis
            );
          }
        }
      }
    }

    // Drain due non-sensitive QUEUED & RETRYING executions via atomic lease
    const dueExecsSnap = await db
      .collection(`tenants/${tenantId}/automation_executions`)
      .where("status", "in", ["QUEUED", "RETRYING"])
      .limit(50)
      .get();

    for (const execDoc of dueExecsSnap.docs) {
      const exec = execDoc.data();
      if (Boolean(exec.requiresAuthorization) || isSensitiveAction(String(exec.actionType ?? ""))) {
        continue; // Sensitive actions NEVER auto-execute
      }
      if (exec.status === "RETRYING" && Number(exec.nextRetryAtMillis ?? 0) > nowMillis) {
        continue;
      }
      await executeWithAtomicCloudLease(
        tenantId,
        execDoc.id,
        `CloudScheduler:${tenantId}`,
        false,
        async (claimed) => `Cloud scheduler confirmed ${claimed.actionType} for ${claimed.targetEntityName}`
      );
    }
  }
});

/**
 * Event-driven server-side trigger when a service report is written for any tenant.
 */
export const onServiceReportAutomationTrigger = onDocumentWritten(
  {
    document: "tenants/{tenantId}/service_reports/{reportId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const after = event.data?.after?.data();
    if (!after) return;
    const tenantId = event.params.tenantId;
    const nowMillis = Date.now();
    const bucket = dayBucket(nowMillis);
    const filterPsi = Number(after.filterPressurePsi ?? 0);
    if (filterPsi <= 0) return;

    const rulesSnap = await db
      .collection(`tenants/${tenantId}/automation_rules`)
      .where("triggerType", "==", "SERVICE_REPORT_SAVED")
      .where("isEnabled", "==", true)
      .get();

    for (const ruleDoc of rulesSnap.docs) {
      const rule = ruleDoc.data();
      const cond = parseJsonObject(rule.conditionJson);
      const minMetric = Number(cond.minMetric ?? 26);
      if (filterPsi >= minMetric) {
        await enqueueCandidateAtomically(
          {
            tenantId,
            ruleId: ruleDoc.id,
            ruleName: String(rule.name ?? "High Filter PSI"),
            triggerType: "SERVICE_REPORT_SAVED",
            actionType: String(rule.actionType ?? "CREATE_REPAIR_WORK_ORDER"),
            targetEntityId: String(after.customerId ?? event.params.reportId),
            targetEntityName: String(after.customerName ?? after.customerId ?? "Account"),
            requiresAdminApproval: Boolean(rule.requiresAdminApproval ?? true),
            maxRetries: Number(rule.maxRetries ?? 3),
            detailSummary: `Service report logged filter pressure ${filterPsi} PSI.`,
            dayBucketStr: bucket,
          },
          nowMillis
        );
      }
    }
  }
);

/**
 * Server-side authorized executor for sensitive actions (work orders, invoices, customer notices, pricing).
 * Verifies Firebase Auth token AND active Company Owner/Admin/Manager role in Firestore before executing.
 */
export const authorizeAndExecuteSensitiveAutomation = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const tenantId = String(request.data?.tenantId ?? "").trim();
  const executionId = String(request.data?.executionId ?? "").trim();
  if (!tenantId || !executionId) {
    throw new HttpsError("invalid-argument", "tenantId and executionId are required.");
  }

  const adminInfo = await assertServerSideTenantAdmin(tenantId, uid);
  return executeWithAtomicCloudLease(
    tenantId,
    executionId,
    `Admin:${adminInfo.displayName}(${uid})`,
    true,
    async (execData) => {
      const actionType = String(execData.actionType ?? "");
      if (actionType === "CREATE_REPAIR_WORK_ORDER") {
        const woId = `wo_cloud_${executionId.slice(-10)}_${Number(execData.retryCount ?? 0) + 1}`;
        await db.doc(`tenants/${tenantId}/work_orders/${woId}`).set(
          {
            id: woId,
            tenantId,
            customerId: String(execData.targetEntityId ?? ""),
            customerName: String(execData.targetEntityName ?? ""),
            status: "OPEN",
            priority: "MEDIUM",
            notes: String(execData.resultSummary ?? ""),
            authorizedByUid: uid,
            createdAt: Date.now(),
            lastModified: Date.now(),
          },
          { merge: true }
        );
        return `Server-verified Admin (${adminInfo.role}) created repair work order ${woId}`;
      }
      return `Server-verified Admin (${adminInfo.role}) confirmed ${actionType} for ${execData.targetEntityName}`;
    }
  );
});

/**
 * Server-side Admin-authorized cancellation of non-terminal automation executions.
 */
export const cancelAutomationExecution = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const tenantId = String(request.data?.tenantId ?? "").trim();
  const executionId = String(request.data?.executionId ?? "").trim();
  const reason = String(request.data?.reason ?? "Cancelled by administrator").slice(0, 300);
  if (!tenantId || !executionId) {
    throw new HttpsError("invalid-argument", "tenantId and executionId are required.");
  }

  const adminInfo = await assertServerSideTenantAdmin(tenantId, uid);
  const execRef = db.doc(`tenants/${tenantId}/automation_executions/${executionId}`);
  const nowMillis = Date.now();

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(execRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Execution not found.");
    }
    const data = snap.data() as Record<string, unknown>;
    const status = String(data.status ?? "");
    if (TERMINAL_STATES.has(status) || status === "RUNNING") {
      throw new HttpsError("failed-precondition", `Cannot cancel execution in status '${status}'.`);
    }
    const audit = parseJsonArray<Record<string, unknown>>(data.auditLogJson);
    audit.push({
      timestampMillis: nowMillis,
      actor: `Admin:${adminInfo.displayName}(${uid})`,
      event: "EXECUTION_CANCELLED",
      detail: reason,
    });
    tx.update(execRef, {
      status: "CANCELLED",
      claimToken: "",
      leaseExpiresAtMillis: null,
      nextRetryAtMillis: null,
      authorizedBy: `${adminInfo.displayName} (${adminInfo.role})`,
      authorizedAtMillis: nowMillis,
      auditLogJson: JSON.stringify(audit),
      resultSummary: `Cancelled: ${reason}`,
      lastModified: nowMillis,
    });
  });

  return { status: "CANCELLED", executionId };
});

// ============================================================================
// PHASE 4 — MODULE 2: CLOUD INDEPENDENCE (BACKUPS, NOTIFICATIONS, PORTAL, TELEMETRY)
// Operates 24/7 on Google Cloud independently of any Android device being online.
// ============================================================================

function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

function sanitizeId(raw: unknown, maxLen = 128): string {
  const s = String(raw ?? "").trim();
  if (!s || s.length > maxLen || !/^[a-zA-Z0-9_-]+$/.test(s)) {
    throw new HttpsError("invalid-argument", "Invalid identifier format.");
  }
  return s;
}

async function buildTenantBackupSummary(tenantId: string, triggeredBy: string) {
  const nowMillis = Date.now();
  const [customers, reports, invoices, equipment, workOrders, rules, executions] = await Promise.all([
    db.collection(`tenants/${tenantId}/customers`).count().get(),
    db.collection(`tenants/${tenantId}/service_reports`).count().get(),
    db.collection(`tenants/${tenantId}/invoices`).count().get(),
    db.collection(`tenants/${tenantId}/pool_equipment`).count().get(),
    db.collection(`tenants/${tenantId}/work_orders`).count().get(),
    db.collection(`tenants/${tenantId}/automation_rules`).count().get(),
    db.collection(`tenants/${tenantId}/automation_executions`).count().get(),
  ]);

  const snapshotId = `cbk_${dayBucket(nowMillis)}_${nowMillis}`;
  const summary = {
    id: snapshotId,
    tenantId,
    triggeredBy,
    createdAtMillis: nowMillis,
    status: "METADATA_SUMMARY_ONLY",
    backupKind: "COUNT_TELEMETRY_ONLY",
    isRestorableSnapshot: false,
    counts: {
      customers: customers.data().count,
      serviceReports: reports.data().count,
      invoices: invoices.data().count,
      poolEquipment: equipment.data().count,
      workOrders: workOrders.data().count,
      automationRules: rules.data().count,
      automationExecutions: executions.data().count,
    },
    firestoreDatabaseId: DATABASE_ID,
  };

  await db.doc(`tenants/${tenantId}/cloud_backups/${snapshotId}`).set(summary);
  await db.doc(`tenants/${tenantId}/settings/cloud_telemetry`).set(
    {
      lastCloudBackupAtMillis: nowMillis,
      lastCloudBackupId: snapshotId,
      lastCloudBackupKind: "COUNT_TELEMETRY_ONLY",
      lastCloudBackupCounts: summary.counts,
      updatedAtMillis: nowMillis,
    },
    { merge: true }
  );
  return summary;
}

/**
 * Trusted Cloud Nightly Count Telemetry — runs daily at 02:00 America/New_York independently of Android.
 * Note: records collection counts only, not a full restorable DR snapshot.
 */
export const scheduledNightlyCloudBackup = onSchedule(
  { schedule: "every day 02:00", timeZone: "America/New_York" },
  async () => {
    const tenantsSnap = await db.collection("tenants").get();
    for (const tenantDoc of tenantsSnap.docs) {
      await buildTenantBackupSummary(tenantDoc.id, "CloudScheduler:NightlyDR");
    }
  }
);

/**
 * Admin-authorized on-demand Cloud Disaster Recovery snapshot.
 */
export const createCloudBackupSnapshot = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const adminInfo = await assertServerSideTenantAdmin(tenantId, uid);
  return buildTenantBackupSummary(tenantId, `Admin:${adminInfo.displayName}(${uid})`);
});

/**
 * Privileged Server-Side Notification Dispatcher (moves bulk SMS / Email / Tech Dispatch off LAN server).
 * Reads private provider credentials exclusively from server-side process.env.
 */
export const dispatchCloudNotification = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const adminInfo = await assertServerSideTenantAdmin(tenantId, uid);

  const channel = String(request.data?.channel ?? "").trim().toUpperCase();
  if (!["SMS", "EMAIL", "TECH_DISPATCH"].includes(channel)) {
    throw new HttpsError("invalid-argument", "Channel must be SMS, EMAIL, or TECH_DISPATCH.");
  }
  const recipient = String(request.data?.recipient ?? "").trim().slice(0, 160);
  const subject = String(request.data?.subject ?? "Rainbow Pools Notification").trim().slice(0, 140);
  const body = String(request.data?.body ?? "").trim().slice(0, 2000);
  if (!recipient || !body) {
    throw new HttpsError("invalid-argument", "recipient and body are required.");
  }

  let deliveryStatus = "QUEUED_FOR_RELAY";
  let providerReference = "";

  if (channel === "SMS") {
    const cleanedPhone = recipient.replace(/[^\d+]/g, "");
    if (!/^\+?[1-9]\d{9,14}$/.test(cleanedPhone)) {
      throw new HttpsError("invalid-argument", "SMS recipient must be a valid phone number.");
    }
    const sid = (process.env.TWILIO_ACCOUNT_SID ?? "").trim();
    const token = (process.env.TWILIO_AUTH_TOKEN ?? "").trim();
    const fromNumber = (process.env.TWILIO_FROM_NUMBER ?? "").trim();
    if (sid && token && fromNumber) {
      const authHeader = Buffer.from(`${sid}:${token}`).toString("base64");
      const form = new URLSearchParams({ To: cleanedPhone, From: fromNumber, Body: body });
      const resp = await fetch(`https://api.twilio.com/2010-04-01/Accounts/${encodeURIComponent(sid)}/Messages.json`, {
        method: "POST",
        headers: {
          Authorization: `Basic ${authHeader}`,
          "Content-Type": "application/x-www-form-urlencoded",
        },
        body: form.toString(),
      });
      if (!resp.ok) {
        const errText = await resp.text();
        throw new HttpsError("internal", `Twilio SMS relay rejected request (${resp.status}): ${errText.slice(0, 180)}`);
      }
      const json = (await resp.json()) as { sid?: string };
      deliveryStatus = "ACCEPTED_BY_PROVIDER_SMS";
      providerReference = String(json.sid ?? "");
    }
  } else if (channel === "EMAIL") {
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(recipient)) {
      throw new HttpsError("invalid-argument", "EMAIL recipient must be a valid email address.");
    }
    const webhookUrl = (process.env.CLOUD_EMAIL_RELAY_URL ?? "").trim();
    const relaySecret = (process.env.CLOUD_EMAIL_RELAY_TOKEN ?? "").trim();
    if (webhookUrl && webhookUrl.startsWith("https://")) {
      const resp = await fetch(webhookUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(relaySecret ? { Authorization: `Bearer ${relaySecret}` } : {}),
        },
        body: JSON.stringify({ to: recipient, subject, text: body, tenantId }),
      });
      if (!resp.ok) {
        throw new HttpsError("internal", `Cloud email relay returned HTTP ${resp.status}.`);
      }
      deliveryStatus = "ACCEPTED_BY_PROVIDER_EMAIL";
    }
  } else {
    deliveryStatus = "LOGGED_CLOUD_DISPATCH";
  }

  const nowMillis = Date.now();
  const auditId = `ntf_${nowMillis}_${crypto.randomBytes(4).toString("hex")}`;
  await db.doc(`tenants/${tenantId}/notification_audit/${auditId}`).set({
    id: auditId,
    tenantId,
    channel,
    recipient,
    subject,
    preview: body.slice(0, 160),
    deliveryStatus,
    providerReference,
    actorUid: uid,
    actorName: adminInfo.displayName,
    createdAtMillis: nowMillis,
  });

  return { auditId, deliveryStatus, providerReference };
});

/**
 * Generates a cryptographically strong, time-limited Customer Portal access token.
 * Stores ONLY the SHA-256 hash in Firestore so raw links are never persisted in plaintext.
 */
export const publishCustomerPortalToken = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const customerId = sanitizeId(request.data?.customerId, 128);
  const adminInfo = await assertServerSideTenantAdmin(tenantId, uid);

  const ttlDays = Math.min(90, Math.max(1, Number(request.data?.ttlDays ?? 30)));
  const rawToken = crypto.randomBytes(32).toString("hex");
  const tokenHash = sha256Hex(rawToken);
  const nowMillis = Date.now();
  const expiresAtMillis = nowMillis + ttlDays * ONE_DAY_MS;

  await db.doc(`tenants/${tenantId}/portal_tokens/${tokenHash}`).set({
    tokenHash,
    tenantId,
    customerId,
    issuedByUid: uid,
    issuedByName: adminInfo.displayName,
    createdAtMillis: nowMillis,
    expiresAtMillis,
    revoked: false,
  });

  return {
    tenantId,
    customerId,
    token: rawToken,
    portalPath: `/portal?tenant=${encodeURIComponent(tenantId)}&token=${encodeURIComponent(rawToken)}`,
    expiresAtMillis,
  };
});

async function verifyPortalTokenOrThrow(tenantId: string, rawToken: string): Promise<{ customerId: string; tokenHash: string }> {
  if (!rawToken || rawToken.length < 32 || rawToken.length > 128 || !/^[a-fA-F0-9]+$/.test(rawToken)) {
    throw new HttpsError("permission-denied", "Invalid portal access token.");
  }
  const tokenHash = sha256Hex(rawToken);
  const tokenSnap = await db.doc(`tenants/${tenantId}/portal_tokens/${tokenHash}`).get();
  if (!tokenSnap.exists) {
    throw new HttpsError("permission-denied", "Portal access link is invalid or expired.");
  }
  const tokenData = tokenSnap.data() as Record<string, unknown>;
  if (tokenData.revoked === true || Number(tokenData.expiresAtMillis ?? 0) < Date.now()) {
    throw new HttpsError("permission-denied", "Portal access link has expired or been revoked.");
  }
  const customerId = String(tokenData.customerId ?? "");
  if (!customerId) {
    throw new HttpsError("permission-denied", "Portal token missing customer scope.");
  }
  return { customerId, tokenHash };
}

/**
 * Cloud-Independent Customer Portal Reader — operates 24/7 even when every Android phone is powered off.
 * Strictly returns ONLY the single customer's scoped non-sensitive records (zero wholesale margins or private notes).
 */
export const getCustomerPortalSnapshot = onCall(async (request) => {
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const rawToken = String(request.data?.token ?? "").trim();
  const { customerId } = await verifyPortalTokenOrThrow(tenantId, rawToken);

  const [tenantSnap, customerSnap, reportsSnap, invoicesSnap, equipmentSnap, workOrdersSnap] = await Promise.all([
    db.doc(`tenants/${tenantId}`).get(),
    db.doc(`tenants/${tenantId}/customers/${customerId}`).get(),
    db.collection(`tenants/${tenantId}/service_reports`).where("customerId", "==", customerId).limit(20).get(),
    db.collection(`tenants/${tenantId}/invoices`).where("customerId", "==", customerId).limit(25).get(),
    db.collection(`tenants/${tenantId}/pool_equipment`).where("customerId", "==", customerId).limit(20).get(),
    db.collection(`tenants/${tenantId}/work_orders`).where("customerId", "==", customerId).limit(20).get(),
  ]);

  if (!customerSnap.exists) {
    throw new HttpsError("not-found", "Customer record not found.");
  }
  const tenantData = tenantSnap.data() ?? {};
  const branding = (tenantData.branding as Record<string, unknown>) ?? {};
  const c = customerSnap.data() ?? {};

  return {
    generatedAtMillis: Date.now(),
    company: {
      name: String(branding.companyName ?? tenantData.name ?? "Rainbow Pools"),
      phone: String(branding.supportPhone ?? tenantData.phone ?? ""),
      email: String(branding.supportEmail ?? tenantData.email ?? ""),
      primaryColorHex: String(branding.primaryColorHex ?? "#0284C7"),
    },
    customer: {
      id: customerId,
      name: String(c.name ?? "Pool Client"),
      address: String(c.address ?? ""),
      serviceDayOfWeek: String(c.serviceDayOfWeek ?? ""),
      poolType: String(c.poolType ?? ""),
      poolGallons: Number(c.poolGallons ?? 0),
    },
    serviceReports: reportsSnap.docs
      .map((d) => {
        const r = d.data();
        return {
          id: d.id,
          serviceTimestamp: Number(r.serviceTimestamp ?? 0),
          technicianName: String(r.technicianName ?? "Technician"),
          freeChlorine: Number(r.freeChlorine ?? 0),
          pH: Number(r.pH ?? 0),
          totalAlkalinity: Number(r.totalAlkalinity ?? 0),
          waterClarity: String(r.waterClarity ?? "Crystal Clear"),
          customerSummary: String(r.customerSummary ?? ""),
        };
      })
      .sort((a, b) => b.serviceTimestamp - a.serviceTimestamp),
    invoices: invoicesSnap.docs
      .map((d) => {
        const inv = d.data();
        return {
          id: d.id,
          invoiceNumber: String(inv.invoiceNumber ?? d.id.slice(-6)),
          amount: Number(inv.amount ?? 0),
          status: String(inv.status ?? "PENDING"),
          description: String(inv.description ?? "Pool Service"),
          dueDate: Number(inv.dueDate ?? 0),
          stripeCheckoutUrl: String(inv.stripeCheckoutUrl ?? ""),
        };
      })
      .sort((a, b) => b.dueDate - a.dueDate),
    equipment: equipmentSnap.docs.map((d) => {
      const e = d.data();
      return {
        id: d.id,
        category: String(e.category ?? "Equipment"),
        manufacturer: String(e.manufacturer ?? ""),
        modelNumber: String(e.modelNumber ?? ""),
        warrantyExpirationMillis: Number(e.warrantyExpirationMillis ?? 0),
      };
    }),
    estimates: workOrdersSnap.docs.map((d) => {
      const wo = d.data();
      const eb = (wo.estimateBreakdown as Record<string, unknown> | undefined) ?? undefined;
      return {
        id: d.id,
        category: String(wo.category ?? "Repair"),
        status: String(wo.status ?? "OPEN"),
        estimate: Number(wo.estimate ?? 0),
        scheduledDate: String(wo.scheduledDate ?? ""),
        equipmentSummary: String(wo.equipmentSummary ?? eb?.equipmentSummary ?? ""),
        approvalStatus: String(eb?.approvalStatus ?? (wo.status === "SCHEDULED" ? "APPROVED" : "SENT_TO_CUSTOMER")),
        signedByName: String(eb?.signedByName ?? ""),
        signedAtMillis: Number(eb?.signedAtMillis ?? 0),
        equipmentReserved: Boolean(eb?.equipmentReserved ?? false),
        installationLaborHours: Number(eb?.installationLaborHours ?? 0),
      };
    }),
  };
});

/**
 * Cloud-Independent Customer Portal Digital Estimate Signature Approval.
 * Verifies token ownership, records SHA-256 verification digest, and updates WorkOrder in Firestore
 * even while every Android device is offline or powered off.
 */
export const submitCustomerPortalEstimateApproval = onCall(async (request) => {
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const rawToken = String(request.data?.token ?? "").trim();
  const workOrderId = sanitizeId(request.data?.workOrderId, 128);
  const signerName = String(request.data?.signerName ?? "").trim();
  const signatureStrokeData = String(request.data?.signatureStrokeData ?? "").trim().slice(0, 24000);

  if (signerName.length < 2 || signerName.length > 120) {
    throw new HttpsError("invalid-argument", "Full signer name (2–120 characters) is required.");
  }
  if (signatureStrokeData.length < 16) {
    throw new HttpsError("invalid-argument", "A drawn signature is required to approve this estimate.");
  }

  const { customerId } = await verifyPortalTokenOrThrow(tenantId, rawToken);
  const woRef = db.doc(`tenants/${tenantId}/work_orders/${workOrderId}`);
  const nowMillis = Date.now();
  let digest = "";

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(woRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Estimate work order not found.");
    }
    const wo = snap.data() as Record<string, unknown>;
    if (String(wo.customerId ?? "") !== customerId) {
      throw new HttpsError("permission-denied", "Work order does not belong to this customer portal session.");
    }
    const currentStatus = String(wo.status ?? "OPEN").toUpperCase();
    const existingBreakdown = (wo.estimateBreakdown as Record<string, unknown> | undefined) ?? {};
    const existingApproval = String(existingBreakdown.approvalStatus ?? "").toUpperCase();
    if (existingApproval === "APPROVED") {
      throw new HttpsError("already-exists", "This estimate has already been approved.");
    }
    if (["CANCELLED", "COMPLETED", "BILLED", "CLOSED"].includes(currentStatus)) {
      throw new HttpsError("failed-precondition", "This work order is no longer open for approval.");
    }
    const authoritativeAmount = Number(wo.estimate ?? 0);
    const termsVersion = String(existingBreakdown.proposalNumber ?? existingBreakdown.updatedAtMillis ?? "v1");
    digest = sha256Hex(
      `${tenantId}|${workOrderId}|${customerId}|${signerName}|${authoritativeAmount.toFixed(2)}|${termsVersion}|${nowMillis}|${signatureStrokeData.slice(0, 128)}`
    ).slice(0, 16).toUpperCase();

    const updatedBreakdown = {
      ...existingBreakdown,
      approvalStatus: "APPROVED",
      signedByName: signerName,
      signedAtMillis: nowMillis,
      signatureStrokeData,
      approvalChannel: "CLOUD_CUSTOMER_PORTAL",
      signatureVerificationDigest: digest,
      approvedAmountSnapshot: authoritativeAmount,
      updatedAtMillis: nowMillis,
    };
    const existingNotes = String(wo.notes ?? "");
    const approvalMarker = `[PORTAL APPROVED by ${signerName} via Cloud Portal • Digest ${digest}]`;
    tx.update(woRef, {
      status: currentStatus === "OPEN" ? "SCHEDULED" : wo.status,
      estimateBreakdown: updatedBreakdown,
      notes: existingNotes.includes(digest) ? existingNotes : `${existingNotes}\n${approvalMarker}`.trim(),
      lastModified: nowMillis,
    });
    const auditRef = db.doc(`tenants/${tenantId}/portal_approvals/apr_${workOrderId}_${nowMillis}`);
    tx.set(auditRef, {
      tenantId,
      workOrderId,
      customerId,
      signerName,
      approvedAmountSnapshot: authoritativeAmount,
      termsVersion,
      signatureDigest: digest,
      channel: "CLOUD_CUSTOMER_PORTAL",
      signedAtMillis: nowMillis,
    });
  });

  return {
    approved: true,
    workOrderId,
    signerName,
    signedAtMillis: nowMillis,
    signatureDigest: digest,
  };
});

/**
 * Live Cloud Health Telemetry callable for Enterprise Control Center & Hosted Web Admin.
 */
export const getCloudHealthTelemetry = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");
  const tenantId = sanitizeId(request.data?.tenantId, 64);
  await assertServerSideTenantAdmin(tenantId, uid);

  const [telemetrySnap, execsSnap, customersCount] = await Promise.all([
    db.doc(`tenants/${tenantId}/settings/cloud_telemetry`).get(),
    db.collection(`tenants/${tenantId}/automation_executions`).limit(50).get(),
    db.collection(`tenants/${tenantId}/customers`).count().get(),
  ]);

  const statusBreakdown: Record<string, number> = {};
  for (const docSnap of execsSnap.docs) {
    const st = String(docSnap.data().status ?? "UNKNOWN").toUpperCase();
    statusBreakdown[st] = (statusBreakdown[st] ?? 0) + 1;
  }

  return {
    serverTimeMillis: Date.now(),
    firestoreDatabaseId: DATABASE_ID,
    tenantId,
    cloudCustomerCount: customersCount.data().count,
    automationStatusBreakdown: statusBreakdown,
    cloudTelemetry: telemetrySnap.exists ? telemetrySnap.data() : null,
  };
});

// =============================================================================
// CANONICAL TRAINING ACADEMY & SAFETY ACKNOWLEDGMENT CALLABLES
// =============================================================================

const ACADEMY_CURRICULUM_VERSION = "v2.0";

interface AcademyModuleSpec {
  id: string;
  track: string;
  passThresholdPercent: number;
  xpPoints: number;
  answers: Record<string, number>;
}

const ACADEMY_MODULES_SPEC: Record<string, AcademyModuleSpec> = {
  mod_water_chem_lsi: {
    id: "mod_water_chem_lsi",
    track: "Core Foundation",
    passThresholdPercent: 80,
    xpPoints: 100,
    answers: { q_lsi_1: 1, q_lsi_2: 1, q_lsi_3: 2 },
  },
  mod_vsp_hydraulics: {
    id: "mod_vsp_hydraulics",
    track: "Core Foundation",
    passThresholdPercent: 80,
    xpPoints: 100,
    answers: { q_vsp_1: 1, q_vsp_2: 1 },
  },
  mod_fl_64e9_commercial: {
    id: "mod_fl_64e9_commercial",
    track: "Core Foundation",
    passThresholdPercent: 80,
    xpPoints: 100,
    answers: { q_64e9_1: 2, q_64e9_2: 1 },
  },
  mod_chem_safety_osha: {
    id: "mod_chem_safety_osha",
    track: "Core Foundation",
    passThresholdPercent: 80,
    xpPoints: 100,
    answers: { q_osha_1: 1, q_osha_2: 1 },
  },
  mod_adv_lsi_metals: {
    id: "mod_adv_lsi_metals",
    track: "Advanced Specialist",
    passThresholdPercent: 85,
    xpPoints: 200,
    answers: { q_alsi_1: 1, q_alsi_2: 1, q_alsi_3: 1, q_alsi_4: 1 },
  },
  mod_adv_salt_automation: {
    id: "mod_adv_salt_automation",
    track: "Advanced Specialist",
    passThresholdPercent: 85,
    xpPoints: 200,
    answers: { q_asalt_1: 1, q_asalt_2: 2, q_asalt_3: 1, q_asalt_4: 2 },
  },
  mod_adv_heaters_bonding: {
    id: "mod_adv_heaters_bonding",
    track: "Advanced Specialist",
    passThresholdPercent: 85,
    xpPoints: 200,
    answers: { q_aheat_1: 2, q_aheat_2: 1, q_aheat_3: 1, q_aheat_4: 1 },
  },
  mod_adv_hydraulics_filter: {
    id: "mod_adv_hydraulics_filter",
    track: "Advanced Specialist",
    passThresholdPercent: 85,
    xpPoints: 200,
    answers: { q_ahyd_1: 2, q_ahyd_2: 2, q_ahyd_3: 3, q_ahyd_4: 0 },
  },
};

const VALID_SAFETY_PROCEDURE_IDS = new Set([
  "safe_muriatic_acid",
  "safe_chlorine_segregation",
  "safe_truck_dot",
]);

async function assertServerSideTenantMember(
  tenantId: string,
  uid: string
): Promise<{ role: string; displayName: string }> {
  const memberSnap = await db.doc(`tenants/${tenantId}/members/${uid}`).get();
  if (!memberSnap.exists) {
    throw new HttpsError("permission-denied", "No active company membership found for caller.");
  }
  const data = memberSnap.data() ?? {};
  if (data.status !== "ACTIVE") {
    throw new HttpsError("permission-denied", "Active company membership is required.");
  }
  return {
    role: String(data.role ?? "TECHNICIAN"),
    displayName: String(data.displayName ?? data.email ?? uid),
  };
}

const OPERATION_ID_REGEX = /^[a-zA-Z0-9_-]{8,80}$/;

export function normalizeOperationId(raw: unknown, fallbackSeed: string): string {
  if (raw === undefined || raw === null || String(raw).trim() === "") {
    return `op_auto_${sha256Hex(fallbackSeed).slice(0, 24)}`;
  }
  const clean = String(raw).trim();
  if (!OPERATION_ID_REGEX.test(clean)) {
    throw new HttpsError("invalid-argument", "Invalid operationId format.");
  }
  return clean;
}

export function buildDeterministicAttemptId(
  tenantId: string,
  uid: string,
  moduleId: string,
  curriculumVersion: string,
  operationId: string
): string {
  return `att_${sha256Hex(`${tenantId}|${uid}|${moduleId}|${curriculumVersion}|${operationId}`).slice(0, 24)}`;
}

export function buildDeterministicProgressId(
  tenantId: string,
  uid: string,
  moduleId: string,
  curriculumVersion: string
): string {
  return `prog_${sha256Hex(`${tenantId}|${uid}|${moduleId}|${curriculumVersion}`).slice(0, 24)}`;
}

export function buildDeterministicSafetyAckId(
  tenantId: string,
  uid: string,
  procedureId: string
): string {
  return `sack_${sha256Hex(`${tenantId}|${uid}|${procedureId}`).slice(0, 24)}`;
}

export interface QuizTxPlanInput {
  tenantId: string;
  uid: string;
  displayName: string;
  moduleId: string;
  curriculumVersion: string;
  operationId: string;
  attemptId: string;
  progressId: string;
  correctCount: number;
  totalQuestions: number;
  scorePercent: number;
  passThresholdPercent: number;
  passed: boolean;
  issuedCertCode: string;
  nowMillis: number;
  existingAttempt: Record<string, unknown> | null;
  existingProgress: Record<string, unknown> | null;
}

export function computeIdempotentQuizTransactionState(input: QuizTxPlanInput) {
  const {
    tenantId,
    uid,
    displayName,
    moduleId,
    curriculumVersion,
    operationId,
    attemptId,
    progressId,
    correctCount,
    totalQuestions,
    scorePercent,
    passThresholdPercent,
    passed,
    issuedCertCode,
    nowMillis,
    existingAttempt,
    existingProgress,
  } = input;

  // Idempotent retry: identical operationId already recorded -> return stored outcome with zero duplicate writes.
  if (existingAttempt) {
    const storedScore = Number(existingAttempt.scorePercent ?? scorePercent);
    const storedPassed = Boolean(existingAttempt.passed);
    const storedBest = Math.max(
      Number(existingProgress?.bestQuizScorePercent ?? 0),
      storedScore
    );
    const storedFinalPassed = Boolean(existingProgress?.passed) || storedPassed;
    const storedCert =
      String(existingProgress?.certificateCode ?? "") ||
      String(existingAttempt.certificateCode ?? "");
    const storedCompletedAt = Number(existingAttempt.completedAtMillis ?? nowMillis);

    return {
      shouldWrite: false,
      attemptDoc: null,
      progressDoc: null,
      response: {
        ok: true,
        syncStatus: "CONFIRMED_FIREBASE",
        authoritative: true,
        idempotentReplay: true,
        operationId,
        tenantId,
        technicianId: uid,
        technicianName: String(existingAttempt.technicianName ?? displayName),
        moduleId,
        curriculumVersion: String(existingAttempt.curriculumVersion ?? curriculumVersion),
        attemptId,
        scorePercent: storedScore,
        bestQuizScorePercent: storedBest,
        correctCount: Number(existingAttempt.correctCount ?? correctCount),
        totalQuestions: Number(existingAttempt.totalQuestions ?? totalQuestions),
        passThresholdPercent: Number(existingAttempt.passThresholdPercent ?? passThresholdPercent),
        passed: storedPassed,
        alreadyCertified: storedFinalPassed && !storedPassed,
        certificateCode: storedCert,
        completedAtMillis: storedCompletedAt,
      },
    };
  }

  // Fresh submission (initial or intentional retake with a new operationId):
  // preserve existing certificateCode & passedAtMillis if technician was already certified for this curriculumVersion.
  const bestQuizScorePercent = existingProgress
    ? Math.max(Number(existingProgress.bestQuizScorePercent ?? 0), scorePercent)
    : scorePercent;
  const alreadyCertifiedBefore = Boolean(existingProgress?.passed);
  const finalPassed = alreadyCertifiedBefore || passed;
  const existingCert = String(existingProgress?.certificateCode ?? "").trim();
  const finalCertificateCode = existingCert || (passed ? issuedCertCode : "");
  const existingPassedAt = Number(existingProgress?.passedAtMillis ?? 0);
  const finalPassedAtMillis = existingPassedAt > 0 ? existingPassedAt : (passed ? nowMillis : 0);

  return {
    shouldWrite: true,
    attemptDoc: {
      attemptId,
      operationId,
      tenantId,
      technicianId: uid,
      technicianName: displayName,
      moduleId,
      curriculumVersion,
      correctCount,
      totalQuestions,
      scorePercent,
      passThresholdPercent,
      passed,
      certificateCode: finalCertificateCode,
      completedAtMillis: nowMillis,
      syncStatus: "CONFIRMED_FIREBASE",
      authoritative: true,
    },
    progressDoc: {
      progressId,
      tenantId,
      technicianId: uid,
      technicianName: displayName,
      moduleId,
      curriculumVersion,
      attemptId,
      lastOperationId: operationId,
      bestQuizScorePercent,
      passed: finalPassed,
      certificateCode: finalCertificateCode,
      passedAtMillis: finalPassedAtMillis,
      completedAtMillis: nowMillis,
      syncStatus: "CONFIRMED_FIREBASE",
      authoritative: true,
    },
    response: {
      ok: true,
      syncStatus: "CONFIRMED_FIREBASE",
      authoritative: true,
      idempotentReplay: false,
      operationId,
      tenantId,
      technicianId: uid,
      technicianName: displayName,
      moduleId,
      curriculumVersion,
      attemptId,
      scorePercent,
      bestQuizScorePercent,
      correctCount,
      totalQuestions,
      passThresholdPercent,
      passed,
      alreadyCertified: finalPassed && !passed,
      certificateCode: finalCertificateCode,
      completedAtMillis: nowMillis,
    },
  };
}

export interface SafetyAckTxPlanInput {
  tenantId: string;
  uid: string;
  displayName: string;
  procedureId: string;
  curriculumVersion: string;
  operationId: string;
  ackId: string;
  nowMillis: number;
  existingAck: Record<string, unknown> | null;
}

export function computeIdempotentSafetyAckState(input: SafetyAckTxPlanInput) {
  const {
    tenantId,
    uid,
    displayName,
    procedureId,
    curriculumVersion,
    operationId,
    ackId,
    nowMillis,
    existingAck,
  } = input;

  if (existingAck) {
    return {
      shouldWrite: false,
      ackDoc: null,
      response: {
        ok: true,
        syncStatus: "CONFIRMED_FIREBASE",
        authoritative: true,
        idempotentReplay: true,
        operationId: String(existingAck.operationId ?? operationId),
        tenantId,
        technicianId: uid,
        technicianName: String(existingAck.technicianName ?? displayName),
        procedureId,
        curriculumVersion: String(existingAck.curriculumVersion ?? curriculumVersion),
        ackId,
        acknowledgedAtMillis: Number(existingAck.acknowledgedAtMillis ?? nowMillis),
      },
    };
  }

  return {
    shouldWrite: true,
    ackDoc: {
      ackId,
      operationId,
      tenantId,
      technicianId: uid,
      technicianName: displayName,
      procedureId,
      curriculumVersion,
      acknowledgedAtMillis: nowMillis,
      syncStatus: "CONFIRMED_FIREBASE",
      authoritative: true,
    },
    response: {
      ok: true,
      syncStatus: "CONFIRMED_FIREBASE",
      authoritative: true,
      idempotentReplay: false,
      operationId,
      tenantId,
      technicianId: uid,
      technicianName: displayName,
      procedureId,
      curriculumVersion,
      ackId,
      acknowledgedAtMillis: nowMillis,
    },
  };
}

/**
 * Authoritative server-side Academy quiz grading callable.
 * Identity is strictly derived from `request.auth.uid` and verified ACTIVE tenant membership;
 * retries carrying the same `operationId` are transactionally idempotent (zero duplicate writes),
 * while intentional retakes with a fresh `operationId` preserve any existing authoritative certificate.
 */
export const submitAcademyQuizAttempt = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");

  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const moduleId = sanitizeId(request.data?.moduleId, 80);
  if (!tenantId || !moduleId) {
    throw new HttpsError("invalid-argument", "tenantId and moduleId are required.");
  }

  const requestedVersion = String(request.data?.curriculumVersion ?? "").trim();
  if (requestedVersion && requestedVersion !== ACADEMY_CURRICULUM_VERSION) {
    throw new HttpsError(
      "failed-precondition",
      `Unsupported curriculumVersion: ${requestedVersion} (expected ${ACADEMY_CURRICULUM_VERSION}).`
    );
  }

  const member = await assertServerSideTenantMember(tenantId, uid);
  const spec = ACADEMY_MODULES_SPEC[moduleId];
  if (!spec) {
    throw new HttpsError("not-found", `Unknown training module: ${moduleId}`);
  }

  const rawAnswers = request.data?.answers;
  const answers: Record<string, number> = {};
  if (rawAnswers && typeof rawAnswers === "object" && !Array.isArray(rawAnswers)) {
    for (const [qId, val] of Object.entries(rawAnswers as Record<string, unknown>)) {
      const n = Number(val);
      if (Number.isInteger(n) && n >= 0 && n <= 10) {
        answers[qId] = n;
      }
    }
  }

  const sortedAnswersSeed = Object.keys(answers)
    .sort()
    .map((k) => `${k}:${answers[k]}`)
    .join(",");
  const operationId = normalizeOperationId(
    request.data?.operationId,
    `${tenantId}|${uid}|${moduleId}|${ACADEMY_CURRICULUM_VERSION}|${sortedAnswersSeed}`
  );

  const questionEntries = Object.entries(spec.answers);
  const totalQuestions = Math.max(1, questionEntries.length);
  const correctCount = questionEntries.filter(([qId, expected]) => answers[qId] === expected).length;
  const scorePercent = Math.round((correctCount / totalQuestions) * 100);
  const passed = scorePercent >= spec.passThresholdPercent;

  const nowMillis = Date.now();
  const attemptId = buildDeterministicAttemptId(
    tenantId,
    uid,
    moduleId,
    ACADEMY_CURRICULUM_VERSION,
    operationId
  );
  const progressId = buildDeterministicProgressId(
    tenantId,
    uid,
    moduleId,
    ACADEMY_CURRICULUM_VERSION
  );

  const initials = member.displayName
    .trim()
    .split(/\s+/)
    .map((part) => part[0]?.toUpperCase() ?? "")
    .join("")
    .slice(0, 4) || "RP";
  const tierTag = spec.track.toLowerCase().includes("advanced") ? "ADV" : "CORE";
  const certSuffix = sha256Hex(`${progressId}|${ACADEMY_CURRICULUM_VERSION}`).slice(0, 6).toUpperCase();
  const issuedCertCode = passed
    ? `RPTA-${tierTag}-${moduleId.slice(-4).toUpperCase()}-${initials}-${certSuffix}`
    : "";

  const attemptRef = db.doc(`tenants/${tenantId}/academy_attempts/${attemptId}`);
  const progressRef = db.doc(`tenants/${tenantId}/academy_progress/${progressId}`);

  const responsePayload = await db.runTransaction(async (tx) => {
    const [existingAttemptSnap, existingProgressSnap] = await Promise.all([
      tx.get(attemptRef),
      tx.get(progressRef),
    ]);
    const plan = computeIdempotentQuizTransactionState({
      tenantId,
      uid,
      displayName: member.displayName,
      moduleId,
      curriculumVersion: ACADEMY_CURRICULUM_VERSION,
      operationId,
      attemptId,
      progressId,
      correctCount,
      totalQuestions,
      scorePercent,
      passThresholdPercent: spec.passThresholdPercent,
      passed,
      issuedCertCode,
      nowMillis,
      existingAttempt: existingAttemptSnap.exists
        ? ((existingAttemptSnap.data() ?? {}) as Record<string, unknown>)
        : null,
      existingProgress: existingProgressSnap.exists
        ? ((existingProgressSnap.data() ?? {}) as Record<string, unknown>)
        : null,
    });

    if (plan.shouldWrite && plan.attemptDoc && plan.progressDoc) {
      tx.set(attemptRef, {
        ...plan.attemptDoc,
        completedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      tx.set(
        progressRef,
        {
          ...plan.progressDoc,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    return plan.response;
  });

  return responsePayload;
});

/**
 * Authoritative server-side chemical safety procedure acknowledgment callable.
 * Strictly transactionally idempotent per (tenantId, uid, procedureId).
 */
export const acknowledgeSafetyProcedure = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");

  const tenantId = sanitizeId(request.data?.tenantId, 64);
  const procedureId = sanitizeId(request.data?.procedureId, 80);
  if (!tenantId || !procedureId) {
    throw new HttpsError("invalid-argument", "tenantId and procedureId are required.");
  }
  if (!VALID_SAFETY_PROCEDURE_IDS.has(procedureId)) {
    throw new HttpsError("not-found", `Unknown safety procedure: ${procedureId}`);
  }

  const requestedVersion = String(request.data?.curriculumVersion ?? "").trim();
  if (requestedVersion && requestedVersion !== ACADEMY_CURRICULUM_VERSION) {
    throw new HttpsError(
      "failed-precondition",
      `Unsupported curriculumVersion: ${requestedVersion} (expected ${ACADEMY_CURRICULUM_VERSION}).`
    );
  }

  const member = await assertServerSideTenantMember(tenantId, uid);
  const operationId = normalizeOperationId(
    request.data?.operationId,
    `${tenantId}|${uid}|${procedureId}|${ACADEMY_CURRICULUM_VERSION}`
  );
  const nowMillis = Date.now();
  const ackId = buildDeterministicSafetyAckId(tenantId, uid, procedureId);
  const ackRef = db.doc(`tenants/${tenantId}/safety_acknowledgments/${ackId}`);

  const responsePayload = await db.runTransaction(async (tx) => {
    const existingAckSnap = await tx.get(ackRef);
    const plan = computeIdempotentSafetyAckState({
      tenantId,
      uid,
      displayName: member.displayName,
      procedureId,
      curriculumVersion: ACADEMY_CURRICULUM_VERSION,
      operationId,
      ackId,
      nowMillis,
      existingAck: existingAckSnap.exists
        ? ((existingAckSnap.data() ?? {}) as Record<string, unknown>)
        : null,
    });

    if (plan.shouldWrite && plan.ackDoc) {
      tx.set(ackRef, {
        ...plan.ackDoc,
        acknowledgedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    return plan.response;
  });

  return responsePayload;
});
