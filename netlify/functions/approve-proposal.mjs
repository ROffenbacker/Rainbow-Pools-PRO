import tls from "node:tls";
import crypto from "node:crypto";

/**
 * Rainbow Pools Unlimited LLC — Public Customer Proposal Digital Approval Endpoint
 *
 * Security design:
 *  - Only emails the configured company SMTP_USER mailbox (never an open relay to arbitrary recipients).
 *  - Validates Origin, payload fields, size limits, and strips CRLF header injection characters.
 *  - Embeds the customer's drawn signature PNG (if provided and valid) as a MIME cid: inline attachment
 *    so Gmail/Apple Mail/Outlook render the signed authorization natively.
 */

const EMAIL_REGEX = /^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$/;
const SMTP_TIMEOUT_MS = 20_000;

function resolveAllowedOrigin(origin) {
  if (!origin || typeof origin !== "string") return "";
  try {
    const u = new URL(origin);
    const host = u.hostname.toLowerCase();
    if (
      host === "rainbowpools.netlify.app" ||
      host.endsWith("--rainbowpools.netlify.app") ||
      host === "localhost" ||
      host === "127.0.0.1"
    ) {
      return origin;
    }
  } catch {
    return "";
  }
  return "";
}

function buildCorsHeaders(origin) {
  const allowed = resolveAllowedOrigin(origin);
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    Vary: "Origin",
  };
  if (allowed) {
    headers["Access-Control-Allow-Origin"] = allowed;
    headers["Access-Control-Allow-Headers"] = "Content-Type";
    headers["Access-Control-Allow-Methods"] = "POST, OPTIONS";
  }
  return headers;
}

function jsonResponse(statusCode, payload, origin) {
  return {
    statusCode,
    headers: buildCorsHeaders(origin),
    body: JSON.stringify(payload),
  };
}

function sanitizeHeader(val) {
  return String(val || "").replace(/[\r\n]+/g, " ").trim();
}

function stripWrappingQuotes(raw) {
  const s = String(raw || "").trim();
  if (s.length >= 2 && ((s.startsWith('"') && s.endsWith('"')) || (s.startsWith("'") && s.endsWith("'")))) {
    return s.slice(1, -1).trim();
  }
  return s;
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function encodeBase64Lines(strOrBuf) {
  const b64 = Buffer.isBuffer(strOrBuf)
    ? strOrBuf.toString("base64")
    : Buffer.from(String(strOrBuf), "utf8").toString("base64");
  const lines = [];
  for (let i = 0; i < b64.length; i += 76) {
    lines.push(b64.slice(i, i + 76));
  }
  return lines.join("\r\n");
}

function dotStuff(raw) {
  return String(raw).replace(/\r?\n/g, "\r\n").replace(/(^|\r\n)\./g, "$1..");
}

function buildSignedApprovalMime({
  fromName,
  fromEmail,
  toEmail,
  replyTo,
  subject,
  htmlBody,
  plainBody,
  signatureBase64,
}) {
  const mixedId = crypto.randomBytes(8).toString("hex");
  const relBoundary = `rp_sig_rel_${mixedId}`;
  const altBoundary = `rp_sig_alt_${mixedId}`;
  const safeFrom = sanitizeHeader(fromName).replace(/["<>]/g, "") || "Rainbow Pools";
  const domain = (fromEmail.split("@")[1] || "rainbowpools.netlify.app").replace(/[^A-Za-z0-9.\-]/g, "");
  const messageId = `<sig.${Date.now()}.${crypto.randomBytes(6).toString("hex")}@${domain}>`;

  const headers = [
    `From: "${safeFrom}" <${sanitizeHeader(fromEmail)}>`,
    `To: <${sanitizeHeader(toEmail)}>`,
    `Date: ${new Date().toUTCString()}`,
    `Message-ID: ${messageId}`,
    `Subject: =?UTF-8?B?${Buffer.from(sanitizeHeader(subject), "utf8").toString("base64")}?=`,
    "MIME-Version: 1.0",
  ];
  if (replyTo && EMAIL_REGEX.test(replyTo)) {
    headers.push(`Reply-To: <${sanitizeHeader(replyTo)}>`);
  }

  const altPart = [
    `--${altBoundary}`,
    'Content-Type: text/plain; charset="UTF-8"',
    "Content-Transfer-Encoding: base64",
    "",
    encodeBase64Lines(plainBody),
    `--${altBoundary}`,
    'Content-Type: text/html; charset="UTF-8"',
    "Content-Transfer-Encoding: base64",
    "",
    encodeBase64Lines(htmlBody),
    `--${altBoundary}--`,
  ].join("\r\n");

  if (!signatureBase64) {
    headers.push(`Content-Type: multipart/alternative; boundary="${altBoundary}"`);
    return `${headers.join("\r\n")}\r\n\r\n${altPart}\r\n`;
  }

  headers.push(`Content-Type: multipart/related; type="multipart/alternative"; boundary="${relBoundary}"`);
  const body = [
    `--${relBoundary}`,
    `Content-Type: multipart/alternative; boundary="${altBoundary}"`,
    "",
    altPart,
    `--${relBoundary}`,
    'Content-Type: image/png; name="customer-signature.png"',
    "Content-Transfer-Encoding: base64",
    "Content-ID: <customer-signature>",
    'Content-Disposition: inline; filename="customer-signature.png"',
    "",
    encodeBase64Lines(Buffer.from(signatureBase64, "base64")),
    `--${relBoundary}--`,
  ].join("\r\n");

  return `${headers.join("\r\n")}\r\n\r\n${body}\r\n`;
}

function sendViaImplicitTlsSmtp({ host, port, user, pass, fromEmail, toEmail, mimeMessage }) {
  return new Promise((resolve, reject) => {
    const socket = tls.connect({
      host,
      port,
      servername: host,
      rejectUnauthorized: true,
      timeout: SMTP_TIMEOUT_MS,
    });

    let settled = false;
    let buffer = "";
    let pendingWaiter = null;

    const finishErr = (err) => {
      if (settled) return;
      settled = true;
      try { socket.destroy(); } catch {}
      reject(err);
    };

    socket.setEncoding("utf8");
    socket.on("timeout", () => finishErr(new Error("SMTP connection timed out")));
    socket.on("error", (err) => finishErr(err));

    const tryFlushResponse = () => {
      if (!pendingWaiter) return;
      const lines = buffer.split("\r\n");
      const completeLines = lines.slice(0, -1);
      for (let i = 0; i < completeLines.length; i++) {
        const line = completeLines[i];
        if (/^\d{3} /.test(line)) {
          const consumed = completeLines.slice(0, i + 1);
          buffer = lines.slice(i + 1).join("\r\n");
          const waiter = pendingWaiter;
          pendingWaiter = null;
          waiter.resolve({ code: Number(line.slice(0, 3)), text: consumed.join("\n") });
          return;
        }
      }
    };

    socket.on("data", (chunk) => {
      buffer += chunk;
      tryFlushResponse();
    });

    const readResp = () =>
      new Promise((res, rej) => {
        pendingWaiter = { resolve: res, reject: rej };
        tryFlushResponse();
      });

    const cmd = async (line, expectedCodes) => {
      if (line !== null) socket.write(`${line}\r\n`);
      const resp = await readResp();
      if (!expectedCodes.includes(resp.code)) {
        throw new Error(`SMTP ${resp.code}: ${resp.text}`);
      }
      return resp;
    };

    socket.on("secureConnect", async () => {
      try {
        await cmd(null, [220]);
        await cmd("EHLO rainbowpools.netlify.app", [250]);
        await cmd("AUTH LOGIN", [334]);
        await cmd(Buffer.from(user, "utf8").toString("base64"), [334]);
        await cmd(Buffer.from(pass, "utf8").toString("base64"), [235]);
        await cmd(`MAIL FROM:<${fromEmail}>`, [250]);
        await cmd(`RCPT TO:<${toEmail}>`, [250, 251]);
        await cmd("DATA", [354]);
        socket.write(`${dotStuff(mimeMessage)}\r\n.\r\n`);
        await cmd(null, [250]);
        try { await cmd("QUIT", [221]); } catch {}
        if (!settled) {
          settled = true;
          try { socket.end(); } catch {}
          resolve(true);
        }
      } catch (err) {
        finishErr(err);
      }
    });
  });
}

export async function handler(event) {
  const origin = event.headers?.origin || event.headers?.Origin || "";

  if (event.httpMethod === "OPTIONS") {
    return { statusCode: 204, headers: buildCorsHeaders(origin), body: "" };
  }
  if (event.httpMethod !== "POST") {
    return jsonResponse(405, { ok: false, error: "Method not allowed" }, origin);
  }
  if (origin && !resolveAllowedOrigin(origin)) {
    return jsonResponse(403, { ok: false, error: "Origin not permitted" }, origin);
  }

  let body;
  try {
    body = JSON.parse(event.body || "{}");
  } catch {
    return jsonResponse(400, { ok: false, error: "Invalid JSON payload" }, origin);
  }

  const proposalNumber = String(body.proposalNumber || "").trim().slice(0, 64);
  const workOrderId = String(body.workOrderId || "").trim().slice(0, 80);
  const customerName = String(body.customerName || "").trim().slice(0, 120);
  const customerEmail = String(body.customerEmail || "").trim().slice(0, 160);
  const signerName = String(body.signerName || "").trim().slice(0, 120);
  const category = String(body.category || "Pool Equipment Repair").trim().slice(0, 120);
  const totalAmount = Number(body.totalAmount) || 0;
  const depositAmount = Number(body.depositAmount) || 0;
  const paymentMethod = String(body.paymentMethod || "Selected on Portal").trim().slice(0, 80);
  const verifiedAt = new Date().toISOString();

  if (!proposalNumber || signerName.length < 2) {
    return jsonResponse(400, { ok: false, error: "Proposal number and legal signer name are required." }, origin);
  }
  if (!Number.isFinite(totalAmount) || totalAmount <= 0 || !Number.isFinite(depositAmount) || depositAmount < 0 || depositAmount > totalAmount) {
    return jsonResponse(400, { ok: false, error: "Invalid proposal amount or deposit value." }, origin);
  }

  let signatureBase64 = "";
  const rawSig = String(body.signatureDataUrl || "");
  if (rawSig.startsWith("data:image/png;base64,")) {
    const b64 = rawSig.slice("data:image/png;base64,".length).replace(/\s+/g, "");
    if (b64.length >= 120 && b64.length <= 160_000 && /^[A-Za-z0-9+/=]+$/.test(b64)) {
      signatureBase64 = b64;
    }
  }
  if (!signatureBase64) {
    return jsonResponse(400, { ok: false, error: "A valid drawn signature image is required before approving." }, origin);
  }

  const serverDigest = crypto
    .createHash("sha256")
    .update(`${proposalNumber}|${workOrderId}|${signerName}|${category}|${totalAmount.toFixed(2)}|${depositAmount.toFixed(2)}|${paymentMethod}|${verifiedAt}|${signatureBase64.slice(0, 64)}`)
    .digest("hex")
    .slice(0, 24)
    .toUpperCase();

  const smtpUser = stripWrappingQuotes(process.env.SMTP_USER);
  const smtpPass = stripWrappingQuotes(process.env.SMTP_PASS).replace(/\s+/g, "");
  const smtpHost = stripWrappingQuotes(process.env.SMTP_HOST) || "smtp.gmail.com";
  const smtpPort = Number(stripWrappingQuotes(process.env.SMTP_PORT)) || 465;
  const fromName = stripWrappingQuotes(process.env.SMTP_FROM_NAME) || "Rainbow Pools Customer Portal";

  if (!smtpUser || !smtpPass || !EMAIL_REGEX.test(smtpUser)) {
    return jsonResponse(
      503,
      {
        ok: false,
        notifiedCompany: false,
        error: "Server approval relay is not configured yet. Your approval was not submitted — please contact the office.",
      },
      origin
    );
  }

  const fmtMoney = (n) => `$${(Number(n) || 0).toFixed(2)}`;
  const subject = `APPROVED & SIGNED: ${proposalNumber} — ${customerName || signerName} (${fmtMoney(totalAmount)})`;
  const plainBody = [
    `CUSTOMER PROPOSAL APPROVED & DIGITALLY SIGNED`,
    `Proposal: ${proposalNumber}`,
    workOrderId ? `Work Order ID: ${workOrderId}` : "",
    `Customer: ${customerName || signerName}`,
    customerEmail ? `Customer Email: ${customerEmail}` : "",
    `Signed By: ${signerName}`,
    `Scope: ${category}`,
    `Total Proposal: ${fmtMoney(totalAmount)}`,
    `Deposit Due Now: ${fmtMoney(depositAmount)}`,
    `Payment Method: ${paymentMethod}`,
    `Verified At (UTC): ${verifiedAt}`,
    `Verification Digest: ${serverDigest}`,
  ].filter(Boolean).join("\n");

  const htmlBody = `<!DOCTYPE html><html lang="en"><body style="margin:0;padding:16px;background:#0b1528;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;color:#0f172a;">
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:560px;margin:0 auto;background:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #cbd5e1;">
      <tr><td style="background:#059669;padding:18px 20px;color:#ffffff;">
        <div style="font-size:11px;font-weight:800;letter-spacing:1px;text-transform:uppercase;opacity:0.9;">Customer Portal Approval Confirmed</div>
        <h1 style="margin:4px 0 0;font-size:20px;font-weight:900;">&#10003; ${escapeHtml(proposalNumber)} Approved &amp; Signed</h1>
      </td></tr>
      <tr><td style="padding:18px 20px;font-size:13.5px;line-height:1.5;">
        <p style="margin:0 0 12px;"><strong>${escapeHtml(signerName)}</strong> digitally signed and approved this proposal via the Rainbow Pools Customer Portal.</p>
        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="border:1px solid #e2e8f0;border-radius:10px;overflow:hidden;">
          <tr><td style="padding:8px 12px;background:#f8fafc;color:#475569;font-weight:700;">Customer</td><td style="padding:8px 12px;font-weight:700;">${escapeHtml(customerName || signerName)}</td></tr>
          <tr><td style="padding:8px 12px;background:#f8fafc;color:#475569;font-weight:700;">Scope</td><td style="padding:8px 12px;">${escapeHtml(category)}</td></tr>
          <tr><td style="padding:8px 12px;background:#f8fafc;color:#475569;font-weight:700;">Proposal Total</td><td style="padding:8px 12px;font-weight:800;color:#0b2257;">${escapeHtml(fmtMoney(totalAmount))}</td></tr>
          <tr><td style="padding:8px 12px;background:#f8fafc;color:#475569;font-weight:700;">Deposit Due</td><td style="padding:8px 12px;font-weight:800;color:#059669;">${escapeHtml(fmtMoney(depositAmount))}</td></tr>
          <tr><td style="padding:8px 12px;background:#f8fafc;color:#475569;font-weight:700;">Verification Digest</td><td style="padding:8px 12px;font-family:monospace;font-size:12px;">${escapeHtml(serverDigest)}</td></tr>
        </table>
        ${signatureBase64 ? `<div style="margin-top:14px;padding:12px;border:1px solid #cbd5e1;border-radius:10px;background:#f8fafc;"><div style="font-size:11px;font-weight:700;color:#475569;margin-bottom:6px;">CUSTOMER DIGITAL SIGNATURE</div><img src="cid:customer-signature" alt="Customer Signature" style="max-width:100%;height:auto;max-height:110px;display:block;background:#ffffff;border-radius:6px;padding:4px;"/></div>` : ""}
        <p style="margin:14px 0 0;font-size:11.5px;color:#64748b;">Recorded ${escapeHtml(verifiedAt)} &bull; Work Order: ${escapeHtml(workOrderId || "N/A")}</p>
      </td></tr>
    </table>
  </body></html>`;

  try {
    const mime = buildSignedApprovalMime({
      fromName,
      fromEmail: smtpUser,
      toEmail: smtpUser,
      replyTo: EMAIL_REGEX.test(customerEmail) ? customerEmail : "",
      subject,
      htmlBody,
      plainBody,
      signatureBase64,
    });
    await sendViaImplicitTlsSmtp({
      host: smtpHost,
      port: smtpPort,
      user: smtpUser,
      pass: smtpPass,
      fromEmail: smtpUser,
      toEmail: smtpUser,
      mimeMessage: mime,
    });
    return jsonResponse(
      200,
      { ok: true, notifiedCompany: true, signatureDigest: serverDigest, verifiedAt },
      origin
    );
  } catch (err) {
    return jsonResponse(
      200,
      {
        ok: true,
        notifiedCompany: false,
        signatureDigest: serverDigest,
        verifiedAt,
        warning: err?.message || "SMTP notification pending",
      },
      origin
    );
  }
}
