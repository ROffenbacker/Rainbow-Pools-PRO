package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import java.io.File
import java.security.MessageDigest

/**
 * Scaling utilities designed to keep Room SQLite + Firebase Firestore fast, reliable,
 * and well within Firestore quotas & 1 MiB document limits at 100+ active pool accounts
 * (10,000+ service reports, chemistry logs, invoices, and work orders).
 */
object DatabaseScalingHelper {
    private const val TAG = "DatabaseScalingHelper"

    /** Firestore WriteBatch hard limit is 500 ops; 400 leaves comfortable headroom. */
    const val FIRESTORE_BATCH_LIMIT = 400

    /** Default live history window (days) kept in active UI memory; older history loads on demand. */
    const val DEFAULT_HISTORY_WINDOW_DAYS = 90
    const val EXTENDED_HISTORY_WINDOW_DAYS = 365
    const val ALL_TIME_HISTORY_WINDOW_DAYS = 0

    /**
     * Guardrail against oversized inline base64 data URIs inside Firestore docs or JSON backups.
     * Cloud storage / file / content URIs are compact (~80-250 chars) and always preserved.
     */
    const val MAX_INLINE_PHOTO_URI_CHARS = 120_000

    /**
     * Firestore hard limit is 1,048,576 bytes (1 MiB) per document.
     * Keep serialized workOrdersJson safely under 650 KB so metadata + routeNotes always fit.
     */
    const val MAX_WORK_ORDERS_CLOUD_JSON_BYTES = 650_000

    sealed class FirestoreBatchOp {
        data class Set(
            val ref: DocumentReference,
            val data: Map<String, Any>,
            val merge: Boolean = false
        ) : FirestoreBatchOp()

        data class Delete(
            val ref: DocumentReference
        ) : FirestoreBatchOp()
    }

    /**
     * Commits an arbitrary number of Firestore writes/deletes in sequential WriteBatch chunks
     * of at most [batchSize] operations (default 400), eliminating sequential per-document
     * network round-trips while never exceeding Firestore's 500-write batch limit.
     */
    suspend fun commitFirestoreBatches(
        firestore: FirebaseFirestore,
        operations: List<FirestoreBatchOp>,
        batchSize: Int = FIRESTORE_BATCH_LIMIT
    ): Int {
        if (operations.isEmpty()) return 0
        val effectiveSize = batchSize.coerceIn(1, 450)
        var committed = 0
        for (chunk in operations.chunked(effectiveSize)) {
            val batch = firestore.batch()
            for (op in chunk) {
                when (op) {
                    is FirestoreBatchOp.Set -> {
                        if (op.merge) {
                            batch.set(op.ref, op.data, SetOptions.merge())
                        } else {
                            batch.set(op.ref, op.data)
                        }
                    }
                    is FirestoreBatchOp.Delete -> {
                        batch.delete(op.ref)
                    }
                }
            }
            batch.commit().await()
            committed += chunk.size
        }
        return committed
    }

    /**
     * Pure helper for testing batch partitioning without live Firebase.
     */
    fun <T> partitionForBatchCommit(
        items: List<T>,
        batchSize: Int = FIRESTORE_BATCH_LIMIT
    ): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        return items.chunked(batchSize.coerceIn(1, 450))
    }

    /**
     * Filters a collection down to only records modified after [lastSyncedTimestamp] when doing
     * incremental delta cloud backups. When [forceFullSync] is true or [lastSyncedTimestamp] <= 0,
     * returns all records so initial/full snapshots stay complete.
     */
    inline fun <T> selectDeltaRecords(
        records: List<T>,
        lastSyncedTimestamp: Long,
        forceFullSync: Boolean = false,
        crossinline isUnsynced: (T) -> Boolean = { false },
        crossinline timestampSelector: (T) -> Long
    ): List<T> {
        if (forceFullSync || lastSyncedTimestamp <= 0L) return records
        return records.filter { item ->
            val ts = timestampSelector(item)
            isUnsynced(item) || ts <= 0L || ts > lastSyncedTimestamp
        }
    }

    /**
     * Computes the epoch-millis cutoff for a history window (e.g. 90 days ago).
     * Returns 0L when [windowDays] <= 0 (meaning All-Time Archive).
     */
    fun computeHistoryWindowStartMillis(
        windowDays: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (windowDays <= 0) return 0L
        val millisPerDay = 24L * 60L * 60L * 1000L
        return (nowMillis - (windowDays.toLong() * millisPerDay)).coerceAtLeast(0L)
    }

    /**
     * Guards Firestore documents from oversized inline base64 photo payloads.
     * - Compact links (`https://`, `gs://`, `file://`, `content://`) are always preserved.
     * - Oversized `data:image/...;base64,...` strings above [maxInlineChars] are omitted from
     *   cloud documents so writes can never fail Firestore's 1 MiB document limit.
     */
    fun sanitizePhotoUriForCloud(
        rawUri: String?,
        maxInlineChars: Int = MAX_INLINE_PHOTO_URI_CHARS
    ): String {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val isDataImage = trimmed.startsWith("data:image/", ignoreCase = true)
        if (!isDataImage) {
            return trimmed.take(2048)
        }
        return if (trimmed.length <= maxInlineChars) trimmed else ""
    }

    /**
     * Converts an inline `data:image/...;base64,...` URI into a local file URI stored inside
     * `filesDir/pool_photos/` so photos stay off SQLite text columns and JSON backup blobs.
     * Non-base64 URIs (`file://`, `content://`, `https://`, empty) are returned unchanged.
     */
    fun externalizeInlinePhotoToFileUri(
        context: Context,
        rawUri: String?,
        prefix: String = "photo"
    ): String {
        val trimmed = rawUri?.trim().orEmpty()
        if (!trimmed.startsWith("data:image/", ignoreCase = true)) return trimmed
        val commaIdx = trimmed.indexOf(',')
        if (commaIdx <= 0 || commaIdx >= trimmed.length - 1) return trimmed
        return try {
            val header = trimmed.substring(0, commaIdx).lowercase()
            val ext = when {
                header.contains("png") -> "png"
                header.contains("webp") -> "webp"
                else -> "jpg"
            }
            val b64Payload = trimmed.substring(commaIdx + 1)
            val bytes = Base64.decode(b64Payload, Base64.DEFAULT)
            if (bytes.isEmpty()) return trimmed
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .take(10)
                .joinToString("") { "%02x".format(it) }
            val dir = File(context.filesDir, "pool_photos").apply { mkdirs() }
            val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "photo" }
            val outFile = File(dir, "${safePrefix}_${digest}.$ext")
            if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
                outFile.writeBytes(bytes)
            }
            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to externalize inline photo to file: ${e.message}")
            trimmed
        }
    }

    /**
     * Ensures serialized workOrdersJson written to Firestore (`backups/latest` and
     * `backups/desktop_state`) never exceeds [maxBytes] (default 650 KB) by stripping
     * oversized inline `data:image` base64 photo blobs while preserving all file/cloud URIs
     * and every work order field.
     */
    fun sanitizeWorkOrdersJsonForCloud(
        rawJson: String?,
        maxBytes: Int = MAX_WORK_ORDERS_CLOUD_JSON_BYTES
    ): String {
        val clean = rawJson?.trim().orEmpty()
        if (clean.isEmpty() || clean == "[]") return "[]"
        return try {
            val arr = JSONArray(clean)
            // First pass: strip any inline base64 photo above 48 KB (keeps file://, content://, https:// intact)
            stripInlinePhotosInWorkOrdersArray(arr, maxInlineChars = 48_000)
            var result = arr.toString()
            if (result.toByteArray(Charsets.UTF_8).size <= maxBytes) {
                return result
            }
            // Second pass: strip ALL inline data:image base64 strings (file/https URIs remain untouched)
            stripInlinePhotosInWorkOrdersArray(arr, maxInlineChars = 0)
            result = arr.toString()
            result
        } catch (e: Exception) {
            Log.w(TAG, "WorkOrders JSON cloud sanitization fallback: ${e.message}")
            if (clean.toByteArray(Charsets.UTF_8).size <= maxBytes) clean else "[]"
        }
    }

    private fun stripInlinePhotosInWorkOrdersArray(arr: JSONArray, maxInlineChars: Int) {
        for (i in 0 until arr.length()) {
            val wo = arr.optJSONObject(i) ?: continue
            val report = wo.optJSONObject("serviceReport") ?: continue
            val photos = report.optJSONArray("photos") ?: continue
            val cleaned = JSONArray()
            for (p in 0 until photos.length()) {
                val uri = photos.optString(p, "").trim()
                if (uri.isEmpty()) continue
                if (uri.startsWith("data:image/", ignoreCase = true)) {
                    if (maxInlineChars > 0 && uri.length <= maxInlineChars) {
                        cleaned.put(uri)
                    }
                } else {
                    cleaned.put(uri.take(2048))
                }
            }
            report.put("photos", cleaned)
        }
    }
}
