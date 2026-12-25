import test from "node:test";
import assert from "node:assert/strict";
import { handler as sendEmailHandler } from "../functions/send-email.mjs";
import { handler as approveProposalHandler } from "../functions/approve-proposal.mjs";

const VALID_PNG_DATA_URL = "data:image/png;base64," + "A".repeat(200);

function makeEvent({ method = "POST", headers = {}, body = undefined } = {}) {
  return {
    httpMethod: method,
    headers,
    body: body === undefined ? undefined : (typeof body === "string" ? body : JSON.stringify(body))
  };
}

test("send-email: OPTIONS returns 204 and GET returns 405", async () => {
  const opt = await sendEmailHandler(makeEvent({ method: "OPTIONS" }));
  assert.equal(opt.statusCode, 204);

  const getRes = await sendEmailHandler(makeEvent({ method: "GET" }));
  assert.equal(getRes.statusCode, 405);
});

test("send-email: rejects missing Bearer token with 401", async () => {
  const res = await sendEmailHandler(makeEvent({ body: { to: "client@example.com" } }));
  assert.equal(res.statusCode, 401);
  const parsed = JSON.parse(res.body);
  assert.equal(parsed.ok, false);
});

test("send-email: rejects invalid Bearer token with 401 without calling SMTP", async () => {
  const origFetch = globalThis.fetch;
  globalThis.fetch = async () => ({ ok: false, status: 400, json: async () => ({ error: "INVALID_ID_TOKEN" }) });
  try {
    const res = await sendEmailHandler(
      makeEvent({
        headers: { authorization: "Bearer invalid_token_1234567890_abcdef" },
        body: { to: "client@example.com" }
      })
    );
    assert.equal(res.statusCode, 401);
  } finally {
    globalThis.fetch = origFetch;
  }
});

test("send-email: rejects unverified Google email with 403", async () => {
  const origFetch = globalThis.fetch;
  const origAdmins = process.env.ALLOWED_ADMIN_EMAILS;
  process.env.ALLOWED_ADMIN_EMAILS = "admin@example.com";
  globalThis.fetch = async () => ({
    ok: true,
    json: async () => ({
      users: [{ localId: "u1", email: "admin@example.com", emailVerified: false }]
    })
  });
  try {
    const res = await sendEmailHandler(
      makeEvent({
        headers: { authorization: "Bearer valid_unverified_token_1234567890" },
        body: { to: "client@example.com" }
      })
    );
    assert.equal(res.statusCode, 403);
  } finally {
    globalThis.fetch = origFetch;
    if (origAdmins === undefined) delete process.env.ALLOWED_ADMIN_EMAILS;
    else process.env.ALLOWED_ADMIN_EMAILS = origAdmins;
  }
});

test("send-email: fails closed with 403 when ALLOWED_ADMIN_EMAILS is empty or omits caller", async () => {
  const origFetch = globalThis.fetch;
  const origAdmins = process.env.ALLOWED_ADMIN_EMAILS;
  globalThis.fetch = async () => ({
    ok: true,
    json: async () => ({
      users: [{ localId: "u2", email: "verified-stranger@example.com", emailVerified: true }]
    })
  });
  try {
    delete process.env.ALLOWED_ADMIN_EMAILS;
    const emptyRes = await sendEmailHandler(
      makeEvent({
        headers: { authorization: "Bearer valid_verified_token_1234567890" },
        body: { to: "client@example.com" }
      })
    );
    assert.equal(emptyRes.statusCode, 403);

    process.env.ALLOWED_ADMIN_EMAILS = "owner@example.com";
    const omittedRes = await sendEmailHandler(
      makeEvent({
        headers: { authorization: "Bearer valid_verified_token_1234567890" },
        body: { to: "client@example.com" }
      })
    );
    assert.equal(omittedRes.statusCode, 403);
  } finally {
    globalThis.fetch = origFetch;
    if (origAdmins === undefined) delete process.env.ALLOWED_ADMIN_EMAILS;
    else process.env.ALLOWED_ADMIN_EMAILS = origAdmins;
  }
});

test("approve-proposal: enforces method, origin allowlist, and JSON validity", async () => {
  assert.equal((await approveProposalHandler(makeEvent({ method: "OPTIONS" }))).statusCode, 204);
  assert.equal((await approveProposalHandler(makeEvent({ method: "GET" }))).statusCode, 405);

  const badOrigin = await approveProposalHandler(
    makeEvent({ headers: { origin: "https://evil.attacker.example" }, body: {} })
  );
  assert.equal(badOrigin.statusCode, 403);

  const badJson = await approveProposalHandler(makeEvent({ body: "{not-json" }));
  assert.equal(badJson.statusCode, 400);
});

test("approve-proposal: validates signer name, amounts, deposit bounds, and PNG signature", async () => {
  const missingSigner = await approveProposalHandler(
    makeEvent({ body: { proposalNumber: "PROP-1", totalAmount: 500, signatureDataUrl: VALID_PNG_DATA_URL } })
  );
  assert.equal(missingSigner.statusCode, 400);

  const excessDeposit = await approveProposalHandler(
    makeEvent({
      body: {
        proposalNumber: "PROP-1",
        signerName: "Jane Doe",
        totalAmount: 500,
        depositAmount: 600,
        signatureDataUrl: VALID_PNG_DATA_URL
      }
    })
  );
  assert.equal(excessDeposit.statusCode, 400);

  const zeroTotal = await approveProposalHandler(
    makeEvent({
      body: {
        proposalNumber: "PROP-1",
        signerName: "Jane Doe",
        totalAmount: 0,
        depositAmount: 0,
        signatureDataUrl: VALID_PNG_DATA_URL
      }
    })
  );
  assert.equal(zeroTotal.statusCode, 400);

  const badSig = await approveProposalHandler(
    makeEvent({
      body: {
        proposalNumber: "PROP-1",
        signerName: "Jane Doe",
        totalAmount: 500,
        depositAmount: 100,
        signatureDataUrl: "data:image/png;base64,tiny"
      }
    })
  );
  assert.equal(badSig.statusCode, 400);
});

test("approve-proposal: fails honestly with 503 when SMTP relay is unconfigured", async () => {
  const origUser = process.env.SMTP_USER;
  const origPass = process.env.SMTP_PASS;
  delete process.env.SMTP_USER;
  delete process.env.SMTP_PASS;
  try {
    const res = await approveProposalHandler(
      makeEvent({
        body: {
          proposalNumber: "PROP-99",
          signerName: "Jane Doe",
          totalAmount: 1250,
          depositAmount: 250,
          signatureDataUrl: VALID_PNG_DATA_URL
        }
      })
    );
    assert.equal(res.statusCode, 503);
    const parsed = JSON.parse(res.body);
    assert.equal(parsed.ok, false);
    assert.equal(parsed.notifiedCompany, false);
  } finally {
    if (origUser === undefined) delete process.env.SMTP_USER;
    else process.env.SMTP_USER = origUser;
    if (origPass === undefined) delete process.env.SMTP_PASS;
    else process.env.SMTP_PASS = origPass;
  }
});
