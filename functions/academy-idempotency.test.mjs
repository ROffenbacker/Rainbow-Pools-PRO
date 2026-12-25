import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const fn = require("./lib/index.js");

test("normalizeOperationId accepts valid IDs, deterministically hashes fallback seed, and rejects invalid IDs", () => {
  assert.equal(fn.normalizeOperationId("quiz_op_abc12345", "seed"), "quiz_op_abc12345");

  const fallbackA = fn.normalizeOperationId("", "tenant_a|uid_1|mod_lsi|v2.0|q1:1");
  const fallbackB = fn.normalizeOperationId(undefined, "tenant_a|uid_1|mod_lsi|v2.0|q1:1");
  assert.equal(fallbackA, fallbackB);
  assert.match(fallbackA, /^op_auto_[a-f0-9]{24}$/);

  assert.throws(
    () => fn.normalizeOperationId("bad op with spaces!@#", "seed"),
    (err) => err?.code === "invalid-argument"
  );
  assert.throws(
    () => fn.normalizeOperationId("short", "seed"),
    (err) => err?.code === "invalid-argument"
  );
});

test("submitAcademyQuizAttempt transaction planner: duplicate retry with identical operationId performs zero writes", () => {
  const attemptId = fn.buildDeterministicAttemptId(
    "tenant_rainbow_pools",
    "uid_tech_1",
    "mod_water_chem_lsi",
    "v2.0",
    "quiz_op_retry001"
  );
  const progressId = fn.buildDeterministicProgressId(
    "tenant_rainbow_pools",
    "uid_tech_1",
    "mod_water_chem_lsi",
    "v2.0"
  );

  // First submission
  const first = fn.computeIdempotentQuizTransactionState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    moduleId: "mod_water_chem_lsi",
    curriculumVersion: "v2.0",
    operationId: "quiz_op_retry001",
    attemptId,
    progressId,
    correctCount: 3,
    totalQuestions: 3,
    scorePercent: 100,
    passThresholdPercent: 80,
    passed: true,
    issuedCertCode: "RPTA-CORE-MLSI-AT-112233",
    nowMillis: 1766620000000,
    existingAttempt: null,
    existingProgress: null,
  });

  assert.equal(first.shouldWrite, true);
  assert.equal(first.response.syncStatus, "CONFIRMED_FIREBASE");
  assert.equal(first.response.authoritative, true);
  assert.equal(first.response.idempotentReplay, false);
  assert.equal(first.response.certificateCode, "RPTA-CORE-MLSI-AT-112233");

  // Duplicate retry with identical operationId (network timeout / double-tap / offline queue replay)
  const retry = fn.computeIdempotentQuizTransactionState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    moduleId: "mod_water_chem_lsi",
    curriculumVersion: "v2.0",
    operationId: "quiz_op_retry001",
    attemptId,
    progressId,
    correctCount: 3,
    totalQuestions: 3,
    scorePercent: 100,
    passThresholdPercent: 80,
    passed: true,
    issuedCertCode: "RPTA-CORE-MLSI-AT-999999",
    nowMillis: 1766620050000,
    existingAttempt: first.attemptDoc,
    existingProgress: first.progressDoc,
  });

  assert.equal(retry.shouldWrite, false);
  assert.equal(retry.attemptDoc, null);
  assert.equal(retry.progressDoc, null);
  assert.equal(retry.response.idempotentReplay, true);
  assert.equal(retry.response.syncStatus, "CONFIRMED_FIREBASE");
  assert.equal(retry.response.attemptId, attemptId);
  assert.equal(retry.response.certificateCode, "RPTA-CORE-MLSI-AT-112233");
  assert.equal(retry.response.completedAtMillis, 1766620000000);
});

test("submitAcademyQuizAttempt transaction planner: intentional retake with fresh operationId preserves existing authoritative certificate and passedAtMillis", () => {
  const progressId = fn.buildDeterministicProgressId(
    "tenant_rainbow_pools",
    "uid_tech_1",
    "mod_water_chem_lsi",
    "v2.0"
  );
  const existingProgress = {
    progressId,
    tenantId: "tenant_rainbow_pools",
    technicianId: "uid_tech_1",
    moduleId: "mod_water_chem_lsi",
    curriculumVersion: "v2.0",
    bestQuizScorePercent: 80,
    passed: true,
    certificateCode: "RPTA-CORE-MLSI-AT-ORIG01",
    passedAtMillis: 1766610000000,
  };

  // Fresh retake scoring 100% with new operationId
  const retakeAttemptId = fn.buildDeterministicAttemptId(
    "tenant_rainbow_pools",
    "uid_tech_1",
    "mod_water_chem_lsi",
    "v2.0",
    "quiz_op_retake02"
  );
  const retake = fn.computeIdempotentQuizTransactionState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    moduleId: "mod_water_chem_lsi",
    curriculumVersion: "v2.0",
    operationId: "quiz_op_retake02",
    attemptId: retakeAttemptId,
    progressId,
    correctCount: 3,
    totalQuestions: 3,
    scorePercent: 100,
    passThresholdPercent: 80,
    passed: true,
    issuedCertCode: "RPTA-CORE-MLSI-AT-NEW999",
    nowMillis: 1766625000000,
    existingAttempt: null,
    existingProgress,
  });

  assert.equal(retake.shouldWrite, true);
  assert.equal(retake.response.idempotentReplay, false);
  assert.equal(retake.progressDoc.bestQuizScorePercent, 100);
  assert.equal(retake.progressDoc.certificateCode, "RPTA-CORE-MLSI-AT-ORIG01");
  assert.equal(retake.progressDoc.passedAtMillis, 1766610000000);
  assert.equal(retake.response.certificateCode, "RPTA-CORE-MLSI-AT-ORIG01");

  // Failed retake does NOT revoke existing certification
  const failedRetake = fn.computeIdempotentQuizTransactionState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    moduleId: "mod_water_chem_lsi",
    curriculumVersion: "v2.0",
    operationId: "quiz_op_retake03",
    attemptId: fn.buildDeterministicAttemptId(
      "tenant_rainbow_pools",
      "uid_tech_1",
      "mod_water_chem_lsi",
      "v2.0",
      "quiz_op_retake03"
    ),
    progressId,
    correctCount: 1,
    totalQuestions: 3,
    scorePercent: 33,
    passThresholdPercent: 80,
    passed: false,
    issuedCertCode: "",
    nowMillis: 1766626000000,
    existingAttempt: null,
    existingProgress: retake.progressDoc,
  });

  assert.equal(failedRetake.shouldWrite, true);
  assert.equal(failedRetake.progressDoc.passed, true);
  assert.equal(failedRetake.progressDoc.bestQuizScorePercent, 100);
  assert.equal(failedRetake.progressDoc.certificateCode, "RPTA-CORE-MLSI-AT-ORIG01");
  assert.equal(failedRetake.response.alreadyCertified, true);
});

test("acknowledgeSafetyProcedure transaction planner: duplicate retry performs zero writes and preserves original timestamp", () => {
  const ackId = fn.buildDeterministicSafetyAckId(
    "tenant_rainbow_pools",
    "uid_tech_1",
    "safe_muriatic_acid",
    "v2.0"
  );

  const first = fn.computeIdempotentSafetyAckState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    procedureId: "safe_muriatic_acid",
    curriculumVersion: "v2.0",
    operationId: "sack_op_0001",
    ackId,
    nowMillis: 1766621000000,
    existingAck: null,
  });

  assert.equal(first.shouldWrite, true);
  assert.equal(first.response.syncStatus, "CONFIRMED_FIREBASE");
  assert.equal(first.response.authoritative, true);
  assert.equal(first.response.idempotentReplay, false);
  assert.equal(first.response.acknowledgedAtMillis, 1766621000000);

  const retry = fn.computeIdempotentSafetyAckState({
    tenantId: "tenant_rainbow_pools",
    uid: "uid_tech_1",
    displayName: "Alex Tech",
    procedureId: "safe_muriatic_acid",
    curriculumVersion: "v2.0",
    operationId: "sack_op_0002",
    ackId,
    nowMillis: 1766629999999,
    existingAck: first.ackDoc,
  });

  assert.equal(retry.shouldWrite, false);
  assert.equal(retry.ackDoc, null);
  assert.equal(retry.response.idempotentReplay, true);
  assert.equal(retry.response.syncStatus, "CONFIRMED_FIREBASE");
  assert.equal(retry.response.acknowledgedAtMillis, 1766621000000);
  assert.equal(retry.response.operationId, "sack_op_0001");
});
