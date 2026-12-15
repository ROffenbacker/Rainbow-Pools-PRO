package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

data class LocalSslBundle(
    val sslContext: SSLContext,
    val rootCaCert: X509Certificate,
    val leafCert: X509Certificate,
    val rootCaPemBytes: ByteArray,
    val leafFingerprintSha256: String,
    val rootCaFingerprintSha256: String,
    val coveredIps: List<String>,
    val expiresAtMs: Long
)

/**
 * Pure-Kotlin local TLS/SSL Certificate Authority + Cryptographic Security Token manager
 * for the built-in Rainbow Pools Wi-Fi Admin Server.
 *
 * Generates and persists:
 * 1. A 2048-bit RSA local Root CA (CA:TRUE, valid 10 years) exportable as a standard `.crt`
 *    so desktop/mobile browsers can permanently trust the local HTTPS server (eliminating "Not Secure").
 * 2. A 2048-bit RSA Leaf TLS Server certificate signed by the Root CA with Subject Alternative Names
 *    (DNS:localhost, IP:127.0.0.1, and all active LAN IPv4 addresses, valid 397 days per Chrome/Safari rules).
 *    Automatically regenerates the leaf cert if the phone's Wi-Fi IP changes while keeping the same Root CA.
 * 3. A 256-bit cryptographically random local API Security Token stored in EncryptedSharedPreferences.
 */
class LocalSslCertificateManager(private val context: Context) {

    private val tag = "LocalSslCertManager"
    private val secureRandom = SecureRandom()
    private val sslDir: File
        get() = File(context.filesDir, "local_ssl").apply {
            if (!exists()) mkdirs()
        }

    private val tokenPrefs by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                TOKEN_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.w(tag, "EncryptedSharedPreferences unavailable in this runtime; falling back to private prefs: ${e.message}")
            context.getSharedPreferences(TOKEN_PREFS_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    @Synchronized
    fun getOrCreateSecurityToken(): String {
        val existing = tokenPrefs.getString(KEY_API_TOKEN, null)?.trim().orEmpty()
        if (existing.length >= 32) return existing
        return rotateSecurityToken()
    }

    @Synchronized
    fun rotateSecurityToken(): String {
        val raw = ByteArray(32)
        secureRandom.nextBytes(raw)
        val encoded = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val token = "rp_$encoded"
        tokenPrefs.edit().putString(KEY_API_TOKEN, token).apply()
        return token
    }

    fun isValidSecurityToken(candidate: String?): Boolean {
        val clean = candidate?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val expected = getOrCreateSecurityToken()
        return MessageDigest.isEqual(
            clean.toByteArray(StandardCharsets.UTF_8),
            expected.toByteArray(StandardCharsets.UTF_8)
        )
    }

    fun isTokenRequiredOnLan(): Boolean {
        return tokenPrefs.getBoolean(KEY_REQUIRE_TOKEN_LAN, true)
    }

    fun setTokenRequiredOnLan(required: Boolean) {
        tokenPrefs.edit().putBoolean(KEY_REQUIRE_TOKEN_LAN, required).apply()
    }

    @Synchronized
    fun getOrCreateSslBundle(lanIps: List<String>): LocalSslBundle {
        val normalizedIps = (listOf("127.0.0.1") + lanIps)
            .map { it.trim() }
            .filter { isValidIpv4(it) }
            .distinct()
            .sorted()

        val (rootKey, rootCert) = loadOrCreateRootCa()
        val (leafKey, leafCert) = loadOrCreateLeafCert(rootKey, rootCert, normalizedIps)

        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
        val ksPassword = CharArray(0)
        keyStore.load(null, ksPassword)
        keyStore.setKeyEntry("rainbow_local_tls", leafKey, ksPassword, arrayOf(leafCert, rootCert))

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(keyStore, ksPassword)

        val sslContext = runCatching { SSLContext.getInstance("TLS", "Conscrypt") }
            .getOrElse { SSLContext.getInstance("TLS") }
        sslContext.init(kmf.keyManagers, null, secureRandom)

        return LocalSslBundle(
            sslContext = sslContext,
            rootCaCert = rootCert,
            leafCert = leafCert,
            rootCaPemBytes = toPemCertificate(rootCert.encoded),
            leafFingerprintSha256 = sha256Fingerprint(leafCert.encoded),
            rootCaFingerprintSha256 = sha256Fingerprint(rootCert.encoded),
            coveredIps = normalizedIps,
            expiresAtMs = leafCert.notAfter.time
        )
    }

    @Synchronized
    fun regenerateCertificates(lanIps: List<String>): LocalSslBundle {
        listOf(ROOT_KEY_FILE, ROOT_CERT_FILE, LEAF_KEY_FILE, LEAF_CERT_FILE, LEAF_IPS_FILE).forEach { name ->
            runCatching { File(sslDir, name).delete() }
        }
        return getOrCreateSslBundle(lanIps)
    }

    fun getRootCaPemBytes(lanIps: List<String>): ByteArray {
        val (_, rootCert) = loadOrCreateRootCa()
        return toPemCertificate(rootCert.encoded)
    }

    private fun loadOrCreateRootCa(): Pair<PrivateKey, X509Certificate> {
        val keyFile = File(sslDir, ROOT_KEY_FILE)
        val certFile = File(sslDir, ROOT_CERT_FILE)
        if (keyFile.exists() && certFile.exists()) {
            val loaded = runCatching {
                val priv = decodeRsaPrivateKey(keyFile.readBytes())
                val cert = parseX509(certFile.readBytes())
                cert.checkValidity(Date(System.currentTimeMillis() + 7L * 86_400_000L))
                priv to cert
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val kp = generateRsa2048KeyPair()
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L) // -1 day clock skew margin
        val notAfter = Date(now + 3650L * 86_400_000L) // 10 years
        val subjectDn = buildDistinguishedName(
            org = "Rainbow Pools Unlimited LLC",
            commonName = "Rainbow Pools Local Root CA"
        )
        val ski = computeSki(kp.public.encoded)
        val extensions = listOf(
            // BasicConstraints (critical): CA=TRUE, pathLenConstraint=0
            derExtension(
                oid = OID_BASIC_CONSTRAINTS,
                critical = true,
                value = derSequence(derBoolean(true), derInteger(BigInteger.ZERO))
            ),
            // KeyUsage (critical): digitalSignature (bit 0) + keyCertSign (bit 5) + cRLSign (bit 6) -> 0x86, unusedBits=1
            derExtension(
                oid = OID_KEY_USAGE,
                critical = true,
                value = derBitString(byteArrayOf(0x86.toByte()), unusedBits = 1)
            ),
            // SubjectKeyIdentifier
            derExtension(
                oid = OID_SUBJECT_KEY_ID,
                critical = false,
                value = derOctetString(ski)
            )
        )

        val derBytes = buildSignedX509V3(
            issuerDn = subjectDn,
            subjectDn = subjectDn,
            subjectPublicKeyInfo = kp.public.encoded,
            notBefore = notBefore,
            notAfter = notAfter,
            extensions = extensions,
            signingKey = kp.private
        )
        val cert = parseX509(derBytes)
        cert.verify(kp.public)

        writePrivateFile(keyFile, kp.private.encoded)
        writePrivateFile(certFile, derBytes)
        return kp.private to cert
    }

    private fun loadOrCreateLeafCert(
        rootKey: PrivateKey,
        rootCert: X509Certificate,
        ips: List<String>
    ): Pair<PrivateKey, X509Certificate> {
        val keyFile = File(sslDir, LEAF_KEY_FILE)
        val certFile = File(sslDir, LEAF_CERT_FILE)
        val ipsFile = File(sslDir, LEAF_IPS_FILE)
        val ipSignature = "$LEAF_SCHEMA_VERSION|${ips.joinToString(",")}"

        if (keyFile.exists() && certFile.exists() && ipsFile.exists()) {
            val savedIps = runCatching { ipsFile.readText(StandardCharsets.UTF_8).trim() }.getOrDefault("")
            if (savedIps == ipSignature) {
                val loaded = runCatching {
                    val priv = decodeRsaPrivateKey(keyFile.readBytes())
                    val cert = parseX509(certFile.readBytes())
                    // Ensure at least 14 days remaining validity and signed by current Root CA
                    cert.checkValidity(Date(System.currentTimeMillis() + 14L * 86_400_000L))
                    cert.verify(rootCert.publicKey)
                    priv to cert
                }.getOrNull()
                if (loaded != null) return loaded
            }
        }

        val leafKp = generateRsa2048KeyPair()
        val now = System.currentTimeMillis()
        // Keep total leaf lifetime strictly <= 366 days (well under Chrome/BoringSSL 398-day & Safari 397-day caps)
        val notBefore = Date(now - 3_600_000L)
        val notAfter = Date(now + 365L * 86_400_000L)
        val primaryIp = ips.firstOrNull { it != "127.0.0.1" } ?: "127.0.0.1"
        val issuerDn = buildDistinguishedName(
            org = "Rainbow Pools Unlimited LLC",
            commonName = "Rainbow Pools Local Root CA"
        )
        val subjectDn = buildDistinguishedName(
            org = "Rainbow Pools Unlimited LLC",
            commonName = primaryIp
        )

        val sanEntries = mutableListOf<ByteArray>()
        // dNSName [2] IMPLICIT IA5String: "localhost" and "rainbowpools.local"
        sanEntries.add(derContextPrimitive(2, "localhost".toByteArray(StandardCharsets.US_ASCII)))
        sanEntries.add(derContextPrimitive(2, "rainbowpools.local".toByteArray(StandardCharsets.US_ASCII)))
        // iPAddress [7] IMPLICIT OCTET STRING for each IPv4 address
        for (ip in ips) {
            val addrBytes = runCatching { InetAddress.getByName(ip).address }.getOrNull()
            if (addrBytes != null && addrBytes.size == 4) {
                sanEntries.add(derContextPrimitive(7, addrBytes))
            }
        }

        val rootSki = computeSki(rootCert.publicKey.encoded)
        val leafSki = computeSki(leafKp.public.encoded)
        val extensions = listOf(
            // BasicConstraints (critical): CA=FALSE
            derExtension(
                oid = OID_BASIC_CONSTRAINTS,
                critical = true,
                value = derSequence()
            ),
            // KeyUsage (critical): digitalSignature (bit 0) + keyEncipherment (bit 2) -> 0xA0, unusedBits=5
            derExtension(
                oid = OID_KEY_USAGE,
                critical = true,
                value = derBitString(byteArrayOf(0xA0.toByte()), unusedBits = 5)
            ),
            // ExtendedKeyUsage: id-kp-serverAuth (1.3.6.1.5.5.7.3.1)
            derExtension(
                oid = OID_EXT_KEY_USAGE,
                critical = false,
                value = derSequence(derOid(OID_EKU_SERVER_AUTH))
            ),
            // SubjectAlternativeName
            derExtension(
                oid = OID_SUBJECT_ALT_NAME,
                critical = false,
                value = derSequence(*sanEntries.toTypedArray())
            ),
            // SubjectKeyIdentifier
            derExtension(
                oid = OID_SUBJECT_KEY_ID,
                critical = false,
                value = derOctetString(leafSki)
            ),
            // AuthorityKeyIdentifier: keyIdentifier [0] IMPLICIT
            derExtension(
                oid = OID_AUTHORITY_KEY_ID,
                critical = false,
                value = derSequence(derContextPrimitive(0, rootSki))
            )
        )

        val derBytes = buildSignedX509V3(
            issuerDn = issuerDn,
            subjectDn = subjectDn,
            subjectPublicKeyInfo = leafKp.public.encoded,
            notBefore = notBefore,
            notAfter = notAfter,
            extensions = extensions,
            signingKey = rootKey
        )
        val leafCert = parseX509(derBytes)
        leafCert.verify(rootCert.publicKey)

        writePrivateFile(keyFile, leafKp.private.encoded)
        writePrivateFile(certFile, derBytes)
        writePrivateFile(ipsFile, ipSignature.toByteArray(StandardCharsets.UTF_8))
        return leafKp.private to leafCert
    }

    private fun generateRsa2048KeyPair(): KeyPair {
        return KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048, secureRandom)
        }.generateKeyPair()
    }

    private fun decodeRsaPrivateKey(pkcs8Bytes: ByteArray): PrivateKey {
        return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
    }

    private fun parseX509(derBytes: ByteArray): X509Certificate {
        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(derBytes)) as X509Certificate
    }

    private fun writePrivateFile(file: File, bytes: ByteArray) {
        file.writeBytes(bytes)
        runCatching {
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setExecutable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
        }
    }

    private fun computeSki(spkiDer: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-1").digest(spkiDer)
    }

    private fun buildSignedX509V3(
        issuerDn: ByteArray,
        subjectDn: ByteArray,
        subjectPublicKeyInfo: ByteArray,
        notBefore: Date,
        notAfter: Date,
        extensions: List<ByteArray>,
        signingKey: PrivateKey
    ): ByteArray {
        val serialBytes = ByteArray(16).apply { secureRandom.nextBytes(this) }
        val serial = BigInteger(1, serialBytes).let { if (it == BigInteger.ZERO) BigInteger.ONE else it }
        val sigAlgId = derSequence(derOid(OID_SHA256_WITH_RSA), derNull())

        val versionField = derExplicit(0, derInteger(BigInteger.valueOf(2))) // v3 = 2
        val validity = derSequence(derTime(notBefore), derTime(notAfter))
        val extensionsField = derExplicit(3, derSequence(*extensions.toTypedArray()))

        val tbsCert = derSequence(
            versionField,
            derInteger(serial),
            sigAlgId,
            issuerDn,
            validity,
            subjectDn,
            subjectPublicKeyInfo,
            extensionsField
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(signingKey, secureRandom)
        signer.update(tbsCert)
        val signatureBytes = signer.sign()

        return derSequence(
            tbsCert,
            sigAlgId,
            derBitString(signatureBytes, unusedBits = 0)
        )
    }

    private fun buildDistinguishedName(org: String, commonName: String): ByteArray {
        val orgRdn = derSet(derSequence(derOid(OID_ORGANIZATION_NAME), derUtf8String(org)))
        val cnRdn = derSet(derSequence(derOid(OID_COMMON_NAME), derUtf8String(commonName)))
        return derSequence(orgRdn, cnRdn)
    }

    private fun derExtension(oid: IntArray, critical: Boolean, value: ByteArray): ByteArray {
        return if (critical) {
            derSequence(derOid(oid), derBoolean(true), derOctetString(value))
        } else {
            derSequence(derOid(oid), derOctetString(value))
        }
    }

    private fun derSequence(vararg elements: ByteArray): ByteArray = derTag(0x30, concat(*elements))
    private fun derSet(vararg elements: ByteArray): ByteArray = derTag(0x31, concat(*elements))
    private fun derExplicit(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)
    private fun derContextPrimitive(tagNum: Int, content: ByteArray): ByteArray = derTag(0x80 or tagNum, content)
    private fun derBoolean(v: Boolean): ByteArray = derTag(0x01, byteArrayOf(if (v) 0xFF.toByte() else 0x00))
    private fun derInteger(v: BigInteger): ByteArray = derTag(0x02, v.toByteArray())
    private fun derOctetString(bytes: ByteArray): ByteArray = derTag(0x04, bytes)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derUtf8String(s: String): ByteArray = derTag(0x0C, s.toByteArray(StandardCharsets.UTF_8))

    private fun derBitString(bytes: ByteArray, unusedBits: Int): ByteArray {
        val out = ByteArray(bytes.size + 1)
        out[0] = unusedBits.toByte()
        System.arraycopy(bytes, 0, out, 1, bytes.size)
        return derTag(0x03, out)
    }

    private fun derTime(date: Date): ByteArray {
        // RFC 5280: UTCTime through 2049, GeneralizedTime from 2050 onward
        val utcFmt = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val year = utcFmt.format(date).toIntOrNull() ?: 2026
        return if (year in 1950..2049) {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            derTag(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
        } else {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            derTag(0x18, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
        }
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = IntArray(5)
            var count = 0
            stack[count++] = v and 0x7F
            v = v ushr 7
            while (v > 0) {
                stack[count++] = (v and 0x7F) or 0x80
                v = v ushr 7
            }
            for (j in count - 1 downTo 0) {
                out.write(stack[j])
            }
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val total = arrays.sumOf { it.size }
        val result = ByteArray(total)
        var offset = 0
        for (arr in arrays) {
            System.arraycopy(arr, 0, result, offset, arr.size)
            offset += arr.size
        }
        return result
    }

    private fun toPemCertificate(derBytes: ByteArray): ByteArray {
        val b64 = Base64.encodeToString(derBytes, Base64.NO_WRAP)
        val wrapped = b64.chunked(64).joinToString("\r\n")
        val pem = "-----BEGIN CERTIFICATE-----\r\n$wrapped\r\n-----END CERTIFICATE-----\r\n"
        return pem.toByteArray(StandardCharsets.US_ASCII)
    }

    private fun sha256Fingerprint(derBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(derBytes)
        return digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b.toInt() and 0xFF) }
    }

    private fun isValidIpv4(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            val n = part.toIntOrNull()
            n != null && n in 0..255
        }
    }

    companion object {
        private const val TOKEN_PREFS_NAME = "rainbow_local_ssl_tokens_enc"
        private const val TOKEN_PREFS_FALLBACK = "rainbow_local_ssl_tokens_priv"
        private const val KEY_API_TOKEN = "local_api_security_token"
        private const val KEY_REQUIRE_TOKEN_LAN = "require_local_security_token_lan"

        private const val ROOT_KEY_FILE = "rainbow_root_ca.pk8"
        private const val ROOT_CERT_FILE = "rainbow_root_ca.der"
        private const val LEAF_KEY_FILE = "rainbow_leaf_tls.pk8"
        private const val LEAF_CERT_FILE = "rainbow_leaf_tls.der"
        private const val LEAF_IPS_FILE = "rainbow_leaf_ips.txt"
        private const val LEAF_SCHEMA_VERSION = "v2"

        private val OID_SHA256_WITH_RSA = intArrayOf(1, 2, 840, 113549, 1, 1, 11)
        private val OID_COMMON_NAME = intArrayOf(2, 5, 4, 3)
        private val OID_ORGANIZATION_NAME = intArrayOf(2, 5, 4, 10)
        private val OID_SUBJECT_KEY_ID = intArrayOf(2, 5, 29, 14)
        private val OID_KEY_USAGE = intArrayOf(2, 5, 29, 15)
        private val OID_SUBJECT_ALT_NAME = intArrayOf(2, 5, 29, 17)
        private val OID_BASIC_CONSTRAINTS = intArrayOf(2, 5, 29, 19)
        private val OID_AUTHORITY_KEY_ID = intArrayOf(2, 5, 29, 35)
        private val OID_EXT_KEY_USAGE = intArrayOf(2, 5, 29, 37)
        private val OID_EKU_SERVER_AUTH = intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1)

        fun maskToken(token: String): String {
            val clean = token.trim()
            if (clean.length <= 12) return "••••••••"
            return "${clean.take(7)}••••${clean.takeLast(4)}"
        }

        fun buildUbuntuTrustScript(rootCaPem: String, httpsUrl: String): String {
            val safePem = rootCaPem.replace("\r\n", "\n").trim()
            val safeHttps = httpsUrl.replace("\r", "").replace("\n", "").replace("'", "")
            return """#!/usr/bin/env bash
set -euo pipefail

CERT_DIR="${'$'}HOME/.local/share/rainbowpools"
CERT_FILE="${'$'}CERT_DIR/RainbowPools-Local-CA.crt"
CERT_NICK="Rainbow Pools Local Root CA"
mkdir -p "${'$'}CERT_DIR"

cat <<'EOF_RAINBOW_CA' > "${'$'}CERT_FILE"
$safePem
EOF_RAINBOW_CA

echo "Saved Local Root CA certificate to: ${'$'}CERT_FILE"

if ! command -v certutil >/dev/null 2>&1; then
  echo ""
  echo "Installing libnss3-tools (required so Ubuntu Chrome/Chromium/Brave trusts local HTTPS)..."
  if command -v sudo >/dev/null 2>&1 && command -v apt-get >/dev/null 2>&1; then
    sudo apt-get update -qq && sudo apt-get install -y libnss3-tools
  else
    echo "Please install libnss3-tools (sudo apt install -y libnss3-tools) or import ${'$'}CERT_FILE inside Chrome at chrome://certificate-manager -> Authorities -> Import."
    exit 1
  fi
fi

# 1. Trust in Google Chrome / Chromium / Brave / Edge NSS database (standard Ubuntu)
NSS_DB="${'$'}HOME/.pki/nssdb"
mkdir -p "${'$'}NSS_DB"
if [ ! -f "${'$'}NSS_DB/cert9.db" ]; then
  certutil -d "sql:${'$'}NSS_DB" -N --empty-password
fi
certutil -d "sql:${'$'}NSS_DB" -D -n "${'$'}CERT_NICK" 2>/dev/null || true
certutil -d "sql:${'$'}NSS_DB" -A -t "C,," -n "${'$'}CERT_NICK" -i "${'$'}CERT_FILE"
echo "Trusted in Chrome/Chromium/Brave NSS store (${'$'}NSS_DB)."

# 2. Also trust in Snap Chromium / Snap Firefox / native Firefox profiles if present
for DB_DIR in \
  "${'$'}HOME/snap/chromium/current/.pki/nssdb" \
  "${'$'}HOME/snap/brave/current/.pki/nssdb" \
  "${'$'}HOME/.mozilla/firefox"/*.default* \
  "${'$'}HOME/snap/firefox/common/.mozilla/firefox"/*.default*; do
  if [ -d "${'$'}DB_DIR" ] && [ -f "${'$'}DB_DIR/cert9.db" ]; then
    certutil -d "sql:${'$'}DB_DIR" -D -n "${'$'}CERT_NICK" 2>/dev/null || true
    certutil -d "sql:${'$'}DB_DIR" -A -t "C,," -n "${'$'}CERT_NICK" -i "${'$'}CERT_FILE" && \
      echo "Trusted in browser profile: ${'$'}DB_DIR"
  fi
done

# 3. Also install into Ubuntu system CA store if passwordless/interactive sudo is available
if command -v update-ca-certificates >/dev/null 2>&1 && [ -d /usr/local/share/ca-certificates ]; then
  if sudo -n true 2>/dev/null; then
    sudo cp "${'$'}CERT_FILE" /usr/local/share/ca-certificates/rainbowpools-local-ca.crt
    sudo update-ca-certificates >/dev/null 2>&1 || true
    echo "Also trusted in Ubuntu system CA store."
  fi
fi

echo ""
echo "DONE! Completely close and reopen Google Chrome, then open:"
echo "  $safeHttps"
echo "Chrome will now show a verified HTTPS padlock with no 'Not Secure' warning."
"""
        }

        fun buildWindowsTrustScript(rootCaPem: String, httpsUrl: String): String {
            val safePem = rootCaPem.replace("\r\n", "\n").trim()
            val safeHttps = httpsUrl.replace("\r", "").replace("\n", "").replace("\"", "")
            val echoLines = safePem.lines().joinToString("\r\n") { line -> "echo $line>> \"%CERT_FILE%\"" }
            return "@echo off\r\n" +
                "setlocal\r\n" +
                "set \"CERT_FILE=%TEMP%\\RainbowPools-Local-CA.crt\"\r\n" +
                "if exist \"%CERT_FILE%\" del /f /q \"%CERT_FILE%\"\r\n" +
                "$echoLines\r\n" +
                "echo Installing Rainbow Pools Local Root CA for Google Chrome and Edge...\r\n" +
                "certutil -user -addstore Root \"%CERT_FILE%\"\r\n" +
                "echo.\r\n" +
                "echo Done! Restart Chrome/Edge and open: $safeHttps\r\n" +
                "pause\r\n"
        }

        fun buildMacTrustScript(rootCaPem: String, httpsUrl: String): String {
            val safePem = rootCaPem.replace("\r\n", "\n").trim()
            val safeHttps = httpsUrl.replace("\r", "").replace("\n", "").replace("'", "")
            return """#!/usr/bin/env bash
set -euo pipefail
CERT_FILE="/tmp/RainbowPools-Local-CA.crt"
cat <<'EOF_RAINBOW_CA' > "${'$'}CERT_FILE"
$safePem
EOF_RAINBOW_CA
echo "Adding Rainbow Pools Local Root CA to your macOS login keychain..."
security add-trusted-cert -r trustRoot -k "${'$'}HOME/Library/Keychains/login.keychain-db" "${'$'}CERT_FILE"
echo "Done! Restart Chrome/Safari and open: $safeHttps"
"""
        }

        fun shareRootCaCertificate(context: Context, lanIps: List<String> = listOf("127.0.0.1")) {
            val manager = LocalSslCertificateManager(context)
            val pemBytes = manager.getRootCaPemBytes(lanIps)
            val outFile = File(context.cacheDir, "RainbowPools-Local-CA.crt")
            outFile.writeBytes(pemBytes)
            val fileUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-x509-ca-cert"
                putExtra(Intent.EXTRA_STREAM, fileUri)
                putExtra(Intent.EXTRA_SUBJECT, "Rainbow Pools Local SSL Trust Certificate (.crt)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Install RainbowPools-Local-CA.crt to remove Chrome's 'Not Secure' warning. Ubuntu Chrome: open chrome://certificate-manager -> Authorities -> Import -> check 'Trust this certificate for identifying websites' (or run the Ubuntu installer script from Settings in the portal)."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Install or Share Local SSL Trust Certificate")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }
}
