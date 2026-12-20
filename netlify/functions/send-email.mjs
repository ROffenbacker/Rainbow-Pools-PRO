import tls from "node:tls";
import crypto from "node:crypto";

/**
 * Rainbow Pools Unlimited LLC — Direct Branded HTML SMTP Dispatch (Netlify Function)
 *
 * Zero external npm dependencies (uses Node.js built-in node:tls + node:crypto) so it
 * deploys cleanly on Netlify with `command = ""` and zero build overhead.
 *
 * Security safeguards:
 *  - Verifies caller Firebase ID token server-side via Google Identity Toolkit.
 *  - Reads SMTP credentials exclusively from Netlify server-side environment variables
 *    (SMTP_USER, SMTP_PASS, optional SMTP_HOST, SMTP_PORT, SMTP_FROM_NAME, SMTP_REPLY_TO,
 *     ALLOWED_ADMIN_EMAILS). Never hardcodes passwords or accepts SMTP credentials from client.
 *  - Prevents SMTP header/CRLF injection, enforces strict email & size validation, and restricts CORS.
 *  - Automatically promotes inline `data:image/*;base64,...` images (company logos & proof photos)
 *    to MIME multipart/related `cid:` inline attachments so Gmail/Outlook/Apple Mail render them natively.
 */

const FIREBASE_IDENTITY_LOOKUP_URL =
  "https://identitytoolkit.googleapis.com/v1/accounts:lookup";

// Firebase Web API key (public client identifier for gen-lang-client-0208933751; overrideable via env)
const DEFAULT_FIREBASE_WEB_API_KEY =
  process.env.FIREBASE_WEB_API_KEY || "AIzaSyA02xCPtMg-Wp1fCp3QidDFeoDoGDKE8uk";

const EMAIL_REGEX = /^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$/;
const MAX_HTML_BYTES = 450_000;
const MAX_PLAIN_BYTES = 100_000;
const MAX_BATCH_ITEMS = 25;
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
    const extra = String(process.env.ALLOWED_WEB_ORIGINS || "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean);
    if (extra.includes(origin)) return origin;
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
    headers["Access-Control-Allow-Headers"] = "Content-Type, Authorization";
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
  return String(val ?? "")
    .replace(/[\r\n\0]+/g, " ")
    .trim();
}

function encodeMimeHeaderWord(str) {
  const clean = sanitizeHeader(str);
  if (!clean) return "";
  if (/^[\x20-\x7E]*$/.test(clean)) return clean;
  return `=?UTF-8?B?${Buffer.from(clean, "utf8").toString("base64")}?=`;
}

function extractValidEmails(raw) {
  const normalized = sanitizeHeader(raw).replace(/;/g, ",");
  const seen = new Set();
  const out = [];
  for (const part of normalized.split(",")) {
    let token = part.trim().replace(/^["'.]+|["'.]+$/g, "");
    const lt = token.indexOf("<");
    const gt = token.indexOf(">", lt + 1);
    if (lt >= 0 && gt > lt + 1) {
      token = token.slice(lt + 1, gt).trim();
    }
    if (token.length > 0 && token.length <= 254 && EMAIL_REGEX.test(token)) {
      const lower = token.toLowerCase();
      if (!seen.has(lower)) {
        seen.add(lower);
        out.push(token);
      }
    }
  }
  return out;
}

function wrapBase64(b64) {
  return b64.replace(/.{1,76}/g, "$&\r\n").replace(/\r\n$/, "");
}

function dotStuffSmtpData(raw) {
  const normalized = raw.replace(/\r?\n/g, "\r\n");
  return normalized.replace(/(^|\r\n)\./g, "$1..");
}

function buildMimePayload({ fromEmail, fromName, replyTo, toList, subject, plainText, htmlBody }) {
  const safeFromEmail = sanitizeHeader(fromEmail);
  const safeFromName = sanitizeHeader(fromName || "Rainbow Pools Unlimited LLC");
  const safeReplyTo = sanitizeHeader(replyTo || safeFromEmail);
  const safeSubject = sanitizeHeader(subject || "Rainbow Pools Unlimited LLC");

  const effectivePlain =
    String(plainText || "").trim() ||
    String(htmlBody || "")
      .replace(/<style[\s\S]*?<\/style>/gi, " ")
      .replace(/<[^>]+>/g, " ")
      .replace(/\s+/g, " ")
      .trim() ||
    safeSubject;

  const rawHtml =
    String(htmlBody || "").trim() ||
    `<!DOCTYPE html><html><body><p>${effectivePlain
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/\n/g, "<br/>")}</p></body></html>`;

  // Promote base64 data:image URIs to CID inline parts so Gmail/Outlook render logos & photos
  const inlineParts = [];
  const uriToCid = new Map();
  let cidSeq = 1;
  const effectiveHtml = rawHtml.replace(
    /data:image\/(png|jpeg|jpg|webp|gif);base64,([A-Za-z0-9+/=\s]+)/gi,
    (fullMatch, rawSubtype, rawB64) => {
      if (uriToCid.has(fullMatch)) return `cid:${uriToCid.get(fullMatch)}`;
      const cleanB64 = String(rawB64 || "").replace(/\s+/g, "");
      if (!cleanB64 || cleanB64.length > 2_800_000) return fullMatch;
      const subtype = rawSubtype.toLowerCase() === "jpg" ? "jpeg" : rawSubtype.toLowerCase();
      const cid = `rp_brand_img_${cidSeq++}@rainbowpools`;
      const ext = subtype === "jpeg" ? "jpg" : subtype;
      inlineParts.push({
        cid,
        mimeType: `image/${subtype}`,
        fileName: `inline_${cidSeq}.${ext}`,
        base64: cleanB64,
      });
      uriToCid.set(fullMatch, cid);
      return `cid:${cid}`;
    }
  );

  const altBoundary = `=_rp_alt_${crypto.randomBytes(12).toString("hex")}`;
  const relBoundary = `=_rp_rel_${crypto.randomBytes(12).toString("hex")}`;
  const domainPart = safeFromEmail.includes("@") ? safeFromEmail.split("@")[1] : "rainbowpools.local";
  const messageId = `<${Date.now()}.${crypto.randomBytes(8).toString("hex")}@${domainPart}>`;

  const headers = [
    `Date: ${new Date().toUTCString()}`,
    `Message-ID: ${messageId}`,
    `From: ${safeFromName ? `"${safeFromName.replace(/"/g, "'")}" <${safeFromEmail}>` : `<${safeFromEmail}>`}`,
    `To: ${toList.join(", ")}`,
    ...(EMAIL_REGEX.test(safeReplyTo) ? [`Reply-To: <${safeReplyTo}>`] : []),
    `Subject: ${encodeMimeHeaderWord(safeSubject)}`,
    "MIME-Version: 1.0",
  ];

  const alternativeBody = [
    `--${altBoundary}`,
    'Content-Type: text/plain; charset="UTF-8"',
    "Content-Transfer-Encoding: base64",
    "",
    wrapBase64(Buffer.from(effectivePlain, "utf8").toString("base64")),
    `--${altBoundary}`,
    'Content-Type: text/html; charset="UTF-8"',
    "Content-Transfer-Encoding: base64",
    "",
    wrapBase64(Buffer.from(effectiveHtml, "utf8").toString("base64")),
    `--${altBoundary}--`,
  ].join("\r\n");

  if (inlineParts.length === 0) {
    headers.push(`Content-Type: multipart/alternative; boundary="${altBoundary}"`);
    return `${headers.join("\r\n")}\r\n\r\n${alternativeBody}\r\n`;
  }

  headers.push(`Content-Type: multipart/related; boundary="${relBoundary}"`);
  const relatedChunks = [
    `--${relBoundary}`,
    `Content-Type: multipart/alternative; boundary="${altBoundary}"`,
    "",
    alternativeBody,
  ];
  for (const part of inlineParts) {
    relatedChunks.push(
      `--${relBoundary}`,
      `Content-Type: ${part.mimeType}; name="${part.fileName}"`,
      "Content-Transfer-Encoding: base64",
      `Content-ID: <${part.cid}>`,
      `Content-Disposition: inline; filename="${part.fileName}"`,
      "",
      wrapBase64(part.base64)
    );
  }
  relatedChunks.push(`--${relBoundary}--`);
  return `${headers.join("\r\n")}\r\n\r\n${relatedChunks.join("\r\n")}\r\n`;
}

class SmtpTlsClient {
  constructor({ host, port }) {
    this.host = host;
    this.port = port;
    this.socket = null;
    this.buffer = "";
    this.waiter = null;
  }

  connect() {
    return new Promise((resolve, reject) => {
      const sock = tls.connect(
        {
          host: this.host,
          port: this.port,
          servername: this.host,
          minVersion: "TLSv1.2",
          rejectUnauthorized: true,
        },
        () => {}
      );
      this.socket = sock;
      sock.setEncoding("utf8");
      sock.setTimeout(SMTP_TIMEOUT_MS, () => {
        const err = new Error(`SMTP connection to ${this.host}:${this.port} timed out.`);
        this._failWaiter(err);
        sock.destroy(err);
      });
      sock.on("data", (chunk) => {
        this.buffer += chunk;
        this._tryResolveResponse();
      });
      sock.on("error", (err) => {
        this._failWaiter(err);
      });
      sock.on("close", () => {
        this._failWaiter(new Error("SMTP server closed connection unexpectedly."));
      });
      this._readResponse()
        .then((greeting) => {
          if (greeting.code !== 220) {
            reject(new Error(`Unexpected SMTP greeting (${greeting.code}): ${greeting.message}`));
          } else {
            resolve(greeting);
          }
        })
        .catch(reject);
    });
  }

  _failWaiter(err) {
    if (this.waiter) {
      const w = this.waiter;
      this.waiter = null;
      w.reject(err);
    }
  }

  _tryResolveResponse() {
    if (!this.waiter) return;
    const lines = this.buffer.split(/\r?\n/);
    if (lines.length < 2) return;
    // Complete lines are all elements except the trailing incomplete segment
    let completeCount = lines.length - 1;
    for (let i = 0; i < completeCount; i++) {
      const line = lines[i];
      if (/^\d{3} /.test(line)) {
        const consumed = lines.slice(0, i + 1);
        this.buffer = lines.slice(i + 1).join("\r\n");
        const code = Number(line.slice(0, 3));
        const w = this.waiter;
        this.waiter = null;
        w.resolve({ code, message: consumed.join(" | ") });
        return;
      }
    }
  }

  _readResponse() {
    return new Promise((resolve, reject) => {
      this.waiter = { resolve, reject };
      this._tryResolveResponse();
    });
  }

  async command(cmd, expectedCodes) {
    if (!this.socket || this.socket.destroyed) {
      throw new Error("SMTP socket is not connected.");
    }
    this.socket.write(`${cmd}\r\n`, "utf8");
    const res = await this._readResponse();
    if (!expectedCodes.includes(res.code)) {
      const err = new Error(`SMTP error (${res.code}): ${res.message}`);
      err.smtpCode = res.code;
      throw err;
    }
    return res;
  }

  async sendData(mimePayload) {
    if (!this.socket || this.socket.destroyed) {
      throw new Error("SMTP socket is not connected.");
    }
    const stuffed = dotStuffSmtpData(mimePayload);
    this.socket.write(`${stuffed}\r\n.\r\n`, "utf8");
    const res = await this._readResponse();
    if (res.code !== 250) {
      const err = new Error(`SMTP DATA rejected (${res.code}): ${res.message}`);
      err.smtpCode = res.code;
      throw err;
    }
    return res;
  }

  async quit() {
    if (this.socket && !this.socket.destroyed) {
      try {
        await this.command("QUIT", [221, 250]);
      } catch {
        // Ignore QUIT errors on teardown
      }
      try {
        this.socket.end();
      } catch {
        // Ignore
      }
    }
  }
}

async function verifyFirebaseIdToken(idToken) {
  if (!idToken || typeof idToken !== "string" || idToken.length < 20 || idToken.length > 8192) {
    return null;
  }
  const url = `${FIREBASE_IDENTITY_LOOKUP_URL}?key=${encodeURIComponent(DEFAULT_FIREBASE_WEB_API_KEY)}`;
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ idToken }),
  });
  if (!res.ok) return null;
  const data = await res.json().catch(() => null);
  const user = data?.users?.[0];
  if (!user || !user.localId) return null;
  return {
    uid: String(user.localId),
    email: String(user.email || "").toLowerCase(),
    emailVerified: Boolean(user.emailVerified),
  };
}

export async function handler(event) {
  const origin = event.headers?.origin || event.headers?.Origin || "";

  if (event.httpMethod === "OPTIONS") {
    return {
      statusCode: 204,
      headers: buildCorsHeaders(origin),
      body: "",
    };
  }

  if (event.httpMethod !== "POST") {
    return jsonResponse(405, { ok: false, error: "Method Not Allowed. Use POST." }, origin);
  }

  // 1. Authenticate caller via Firebase Auth ID Token
  const authHeader = event.headers?.authorization || event.headers?.Authorization || "";
  const tokenMatch = /^Bearer\s+(.+)$/i.exec(authHeader.trim());
  if (!tokenMatch) {
    return jsonResponse(
      401,
      { ok: false, error: "Sign in with Google on the Rainbow Pools portal before sending emails." },
      origin
    );
  }

  const verifiedUser = await verifyFirebaseIdToken(tokenMatch[1].trim()).catch(() => null);
  if (!verifiedUser) {
    return jsonResponse(
      401,
      { ok: false, error: "Session expired or invalid Google sign-in token. Please refresh and sign in again." },
      origin
    );
  }

  if (!verifiedUser.emailVerified) {
    return jsonResponse(
      403,
      { ok: false, error: "A verified Google email address is required for direct SMTP dispatch." },
      origin
    );
  }

  const allowedAdmins = String(process.env.ALLOWED_ADMIN_EMAILS || "")
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  if (allowedAdmins.length === 0 || !allowedAdmins.includes(verifiedUser.email)) {
    return jsonResponse(
      403,
      { ok: false, error: "This Google account is not authorized for direct SMTP dispatch." },
      origin
    );
  }

  // 2. Check server-side SMTP credentials (never read passwords from client body)
  const stripWrappingQuotes = (v) => String(v || "").trim().replace(/^["']+|["']+$/g, "").trim();
  const smtpUser = sanitizeHeader(stripWrappingQuotes(process.env.SMTP_USER || ""));
  const smtpPass = stripWrappingQuotes(process.env.SMTP_PASS || "").replace(/\s+/g, "");
  const smtpHost = sanitizeHeader(stripWrappingQuotes(process.env.SMTP_HOST || "smtp.gmail.com")) || "smtp.gmail.com";
  const smtpPort = Number(process.env.SMTP_PORT || 465) || 465;
  const defaultFromName = sanitizeHeader(stripWrappingQuotes(process.env.SMTP_FROM_NAME || "Rainbow Pools Unlimited LLC")) || "Rainbow Pools Unlimited LLC";
  const defaultReplyTo = sanitizeHeader(stripWrappingQuotes(process.env.SMTP_REPLY_TO || smtpUser)) || smtpUser;

  if (!smtpUser || !EMAIL_REGEX.test(smtpUser) || !smtpPass) {
    // Cleanly signal unconfigured so the web portal seamlessly falls back to Cloud Outbox Relay
    return jsonResponse(
      200,
      {
        ok: false,
        unconfigured: true,
        sentCount: 0,
        failedCount: 0,
        error: "Netlify SMTP environment variables (SMTP_USER, SMTP_PASS) are not configured yet.",
      },
      origin
    );
  }

  // 3. Parse and validate request payload
  let body;
  try {
    body = JSON.parse(event.body || "{}");
  } catch {
    return jsonResponse(400, { ok: false, error: "Invalid JSON payload." }, origin);
  }

  const rawItems = Array.isArray(body.items)
    ? body.items
    : [
        {
          toEmail: body.toEmail,
          subject: body.subject,
          htmlBody: body.htmlBody,
          plainText: body.plainText,
          senderName: body.senderName,
          replyTo: body.replyTo,
          name: body.recipientName || "",
        },
      ];

  if (rawItems.length === 0 || rawItems.length > MAX_BATCH_ITEMS) {
    return jsonResponse(
      400,
      { ok: false, error: `Provide between 1 and ${MAX_BATCH_ITEMS} email item(s) per request.` },
      origin
    );
  }

  const validItems = [];
  const errors = [];
  for (const item of rawItems) {
    const recipients = extractValidEmails(item?.toEmail || "");
    const subject = sanitizeHeader(item?.subject || "");
    const htmlBody = String(item?.htmlBody || "");
    const plainText = String(item?.plainText || "");
    if (!recipients.length) {
      errors.push({ email: String(item?.toEmail || ""), name: String(item?.name || ""), reason: "Invalid recipient email address." });
      continue;
    }
    if (!subject || subject.length > 300) {
      errors.push({ email: recipients.join(", "), name: String(item?.name || ""), reason: "Subject is required (max 300 chars)." });
      continue;
    }
    if (!htmlBody && !plainText) {
      errors.push({ email: recipients.join(", "), name: String(item?.name || ""), reason: "Email body cannot be empty." });
      continue;
    }
    if (Buffer.byteLength(htmlBody, "utf8") > MAX_HTML_BYTES || Buffer.byteLength(plainText, "utf8") > MAX_PLAIN_BYTES) {
      errors.push({ email: recipients.join(", "), name: String(item?.name || ""), reason: "Email payload exceeds maximum size limit." });
      continue;
    }
    validItems.push({
      recipients,
      name: String(item?.name || ""),
      subject,
      htmlBody,
      plainText,
      senderName: sanitizeHeader(item?.senderName || defaultFromName) || defaultFromName,
      replyTo: sanitizeHeader(item?.replyTo || defaultReplyTo) || smtpUser,
    });
  }

  if (!validItems.length) {
    return jsonResponse(
      400,
      { ok: false, sentCount: 0, failedCount: errors.length, errors, error: errors[0]?.reason || "No valid recipients." },
      origin
    );
  }

  // 4. Connect over TLS to SMTP server and dispatch full branded MIME HTML email(s)
  const client = new SmtpTlsClient({ host: smtpHost, port: smtpPort });
  const sentRecipients = [];
  let authFailed = false;

  try {
    await client.connect();
    await client.command("EHLO rainbowpools.netlify.app", [250]);
    await client.command("AUTH LOGIN", [334]);
    await client.command(Buffer.from(smtpUser, "utf8").toString("base64"), [334]);
    await client.command(Buffer.from(smtpPass, "utf8").toString("base64"), [235]);

    for (const item of validItems) {
      try {
        await client.command(`MAIL FROM:<${smtpUser}>`, [250]);
        for (const rcpt of item.recipients) {
          await client.command(`RCPT TO:<${rcpt}>`, [250, 251]);
        }
        await client.command("DATA", [354]);
        const mime = buildMimePayload({
          fromEmail: smtpUser,
          fromName: item.senderName,
          replyTo: item.replyTo,
          toList: item.recipients,
          subject: item.subject,
          plainText: item.plainText,
          htmlBody: item.htmlBody,
        });
        await client.sendData(mime);
        sentRecipients.push(...item.recipients);
      } catch (itemErr) {
        errors.push({
          email: item.recipients.join(", "),
          name: item.name,
          reason: itemErr?.message || "SMTP delivery failed.",
        });
        try {
          await client.command("RSET", [250]);
        } catch {
          break;
        }
      }
    }
  } catch (err) {
    if (err?.smtpCode === 535 || err?.smtpCode === 534 || /auth|credential|password/i.test(String(err?.message || ""))) {
      authFailed = true;
    }
    const passLenNote = smtpHost.toLowerCase().includes("gmail") && smtpPass.length !== 16
      ? ` (SMTP_PASS currently has ${smtpPass.length} chars; Google App Passwords are 16 letters)`
      : "";
    const reason = authFailed
      ? `Gmail rejected SMTP_USER (${smtpUser}) / SMTP_PASS in Netlify Environment Variables${passLenNote}. Create a 16-character Google App Password at myaccount.google.com/apppasswords, paste it into Netlify SMTP_PASS, and redeploy.`
      : err?.message || "Direct SMTP connection failed.";
    return jsonResponse(
      200,
      {
        ok: false,
        authFailed,
        sentCount: sentRecipients.length,
        failedCount: validItems.length - sentRecipients.length + errors.length,
        sentRecipients,
        errors: errors.length ? errors : [{ email: validItems[0].recipients.join(", "), name: validItems[0].name, reason }],
        error: reason,
      },
      origin
    );
  } finally {
    await client.quit();
  }

  return jsonResponse(
    200,
    {
      ok: sentRecipients.length > 0 && errors.length === 0,
      sentCount: sentRecipients.length,
      failedCount: errors.length,
      sentRecipients,
      senderEmail: smtpUser,
      transport: "netlify_smtp",
      errors,
      error: errors[0]?.reason || "",
    },
    origin
  );
}
