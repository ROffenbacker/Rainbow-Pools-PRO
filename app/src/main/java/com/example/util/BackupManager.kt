package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.example.data.local.PoolDatabase
import com.example.data.model.BodyOfWater
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.PropertyType
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.TenantConstants
import com.example.data.model.PoolEquipment
import com.example.data.model.EquipmentCategory
import com.example.data.model.WaterChemistryReadingEntity
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

object BackupManager {
    private const val TAG = "BackupManager"
    private const val AUTO_BACKUP_FILE_NAME = "crm_auto_backup.json"
    private const val ROLLING_BACKUP_DIR_NAME = "backups"
    private const val ROLLING_BACKUP_PREFIX = "crm_backup_slot_"
    const val MAX_ROLLING_BACKUP_SLOTS = 5
    private const val KEY_INTEGRITY_SHA256 = "integrity_sha256"
    private const val KEY_INTEGRITY_COUNTS = "integrity_counts"
    private const val KEY_BACKUP_SAVED_AT = "integrity_saved_at_millis"
    private const val TOMBSTONE_PREFS = "sync_tombstones"
    private const val KEY_SERVER_REVISION = "server_revision"
    private const val KEY_PENDING_CLOUD_DELETES = "pending_cloud_deletes"
    private val fileMutex = Mutex()

    data class DatabaseHealthSnapshot(
        val quickCheckOk: Boolean,
        val walMode: Boolean,
        val lastVerifiedBackupMillis: Long,
        val rollingSnapshotCount: Int,
        val primaryChecksumSha256: String,
        val primaryFileBytes: Long,
        val primaryCustomerCount: Int,
        val primaryInvoiceCount: Int,
        val primaryReportCount: Int,
        val primaryChecksumValid: Boolean
    )

    private fun computeSha256Hex(raw: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun computePayloadDigest(rootJson: JSONObject): String {
        // Stable digest of core durable collections & record counts
        val summary = buildString {
            append("c=").append(rootJson.optJSONArray("customers")?.length() ?: 0)
            append("|i=").append(rootJson.optJSONArray("invoices")?.length() ?: 0)
            append("|r=").append(rootJson.optJSONArray("reports")?.length() ?: 0)
            append("|w=").append(rootJson.optJSONArray("water_chemistry_readings")?.length() ?: 0)
            append("|e=").append(rootJson.optJSONArray("pool_equipment")?.length() ?: 0)
            append("|t=").append(rootJson.optJSONArray("technicians")?.length() ?: 0)
            append("|s=").append(rootJson.optJSONArray("route_stops")?.length() ?: 0)
            append("|wo=").append(rootJson.optJSONArray("work_orders")?.length() ?: 0)
            append("|rev=").append(rootJson.optLong("serverRevision", 0L))
            // Bind actual JSON content hash for bit-level corruption detection
            val copy = JSONObject(rootJson.toString())
            copy.remove(KEY_INTEGRITY_SHA256)
            copy.remove(KEY_INTEGRITY_COUNTS)
            copy.remove(KEY_BACKUP_SAVED_AT)
            append("|hash=").append(computeSha256Hex(copy.toString()))
        }
        return computeSha256Hex(summary)
    }

    fun attachIntegrityEnvelope(rootJson: JSONObject, nowMillis: Long = System.currentTimeMillis()) {
        val counts = JSONObject().apply {
            put("customers", rootJson.optJSONArray("customers")?.length() ?: 0)
            put("invoices", rootJson.optJSONArray("invoices")?.length() ?: 0)
            put("reports", rootJson.optJSONArray("reports")?.length() ?: 0)
            put("equipment", rootJson.optJSONArray("pool_equipment")?.length() ?: 0)
            put("chemistry", rootJson.optJSONArray("water_chemistry_readings")?.length() ?: 0)
            put("workOrders", rootJson.optJSONArray("work_orders")?.length() ?: 0)
        }
        rootJson.remove(KEY_INTEGRITY_SHA256)
        rootJson.remove(KEY_INTEGRITY_COUNTS)
        rootJson.remove(KEY_BACKUP_SAVED_AT)
        val digest = computePayloadDigest(rootJson)
        rootJson.put(KEY_INTEGRITY_COUNTS, counts)
        rootJson.put(KEY_BACKUP_SAVED_AT, nowMillis)
        rootJson.put(KEY_INTEGRITY_SHA256, digest)
    }

    /**
     * Verifies the SHA-256 integrity envelope on a backup JSON object.
     * Legacy backups created before envelopes existed are treated as valid (returns true if no envelope is present).
     */
    fun verifyBackupIntegrity(rootJson: JSONObject): Boolean {
        val expected = rootJson.optString(KEY_INTEGRITY_SHA256, "").trim()
        if (expected.isEmpty()) return true
        return computePayloadDigest(rootJson).equals(expected, ignoreCase = true)
    }

    /**
     * Anti-shrink guard preventing accidental overwrite of a healthy backup after an unexpected table wipe.
     * Rejects snapshots that drop >50% of customers, invoices, or reports when the previous backup had >= 2 items.
     */
    fun isSuspiciousShrink(previousJson: JSONObject, candidateJson: JSONObject): Boolean {
        fun shrunk(key: String): Boolean {
            val prevCount = previousJson.optJSONArray(key)?.length() ?: 0
            val nextCount = candidateJson.optJSONArray(key)?.length() ?: 0
            return prevCount >= 2 && nextCount * 2 < prevCount
        }
        return shrunk("customers") || shrunk("invoices") || shrunk("reports")
    }

    private fun rollingBackupDir(context: Context): File {
        val dir = File(context.filesDir, ROLLING_BACKUP_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun rollingBackupSlotFile(context: Context, slot: Int): File =
        File(rollingBackupDir(context), "${ROLLING_BACKUP_PREFIX}${slot}.json")

    private fun rotateRollingBackup(context: Context, currentPrimary: File) {
        if (!currentPrimary.exists() || currentPrimary.length() <= 200L) return
        runCatching {
            // Only archive current primary if it parses cleanly and passes SHA-256 check
            val raw = FileInputStream(currentPrimary).use { InputStreamReader(it, Charsets.UTF_8).readText() }
            val json = JSONObject(raw)
            if (!verifyBackupIntegrity(json)) return
            for (slot in MAX_ROLLING_BACKUP_SLOTS downTo 2) {
                val src = rollingBackupSlotFile(context, slot - 1)
                val dst = rollingBackupSlotFile(context, slot)
                if (src.exists()) {
                    if (dst.exists()) dst.delete()
                    src.renameTo(dst)
                }
            }
            val slot1 = rollingBackupSlotFile(context, 1)
            val tmpSlot = File(rollingBackupDir(context), "${ROLLING_BACKUP_PREFIX}1.json.tmp")
            FileOutputStream(tmpSlot).use { fos ->
                fos.write(raw.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpSlot.renameTo(slot1)) {
                tmpSlot.copyTo(slot1, overwrite = true)
                tmpSlot.delete()
            }
        }
    }

    private fun loadNewestValidBackupJson(context: Context): Pair<File, JSONObject>? {
        val candidates = buildList {
            add(File(context.filesDir, AUTO_BACKUP_FILE_NAME))
            for (slot in 1..MAX_ROLLING_BACKUP_SLOTS) {
                add(rollingBackupSlotFile(context, slot))
            }
        }
        for (file in candidates) {
            if (!file.exists() || file.length() == 0L) continue
            val parsed = runCatching {
                val raw = FileInputStream(file).use { InputStreamReader(it, Charsets.UTF_8).readText() }
                val json = JSONObject(raw)
                if (verifyBackupIntegrity(json)) json else null
            }.getOrNull()
            if (parsed != null) return file to parsed
        }
        return null
    }

    private fun tombstoneKey(collection: String, id: String): String =
        "del_${collection.trim()}_${id.trim()}"

    private val KNOWN_TOMBSTONE_COLLECTIONS = listOf(
        "water_chemistry_readings",
        "pool_equipment",
        "bodies_of_water",
        "service_reports",
        "route_stops",
        "work_orders",
        "route_notes",
        "customers",
        "invoices",
        "chemicals",
        "technicians",
        "reports"
    )

    internal fun parseTombstonePrefKey(prefKey: String): Pair<String, String>? {
        if (!prefKey.startsWith("del_")) return null
        val rest = prefKey.removePrefix("del_")
        for (col in KNOWN_TOMBSTONE_COLLECTIONS) {
            val prefix = "${col}_"
            if (rest.startsWith(prefix)) {
                val id = rest.removePrefix(prefix).trim()
                if (id.isNotEmpty()) {
                    val canonicalCol = if (col == "reports") "service_reports" else col
                    return canonicalCol to id
                }
            }
        }
        return null
    }

    fun getRevision(context: Context): Long {
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getLong(KEY_SERVER_REVISION, 0L)
        if (stored > 0L) return stored
        return File(context.filesDir, AUTO_BACKUP_FILE_NAME).takeIf { it.exists() }?.lastModified() ?: 0L
    }

    fun bumpRevision(context: Context, nowMillis: Long = System.currentTimeMillis()): Long {
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val next = maxOf(nowMillis, prefs.getLong(KEY_SERVER_REVISION, 0L) + 1L)
        prefs.edit().putLong(KEY_SERVER_REVISION, next).commit()
        return next
    }

    fun recordDeletion(
        context: Context,
        collection: String,
        id: String,
        deletedAtMillis: Long = System.currentTimeMillis(),
        queueForCloud: Boolean = true
    ) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putLong(tombstoneKey(canonicalCol, cleanId), deletedAtMillis)
            .putLong(KEY_SERVER_REVISION, maxOf(deletedAtMillis, prefs.getLong(KEY_SERVER_REVISION, 0L) + 1L))
        if (queueForCloud) {
            val pending = (prefs.getStringSet(KEY_PENDING_CLOUD_DELETES, emptySet()) ?: emptySet()).toMutableSet()
            pending.add("$canonicalCol|$cleanId")
            editor.putStringSet(KEY_PENDING_CLOUD_DELETES, pending)
        }
        editor.apply()
        removeCloudConfirmedId(context, canonicalCol, cleanId)
    }

    fun clearDeletion(context: Context, collection: String, id: String) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val pending = (prefs.getStringSet(KEY_PENDING_CLOUD_DELETES, emptySet()) ?: emptySet()).toMutableSet()
        pending.remove("$canonicalCol|$cleanId")
        prefs.edit()
            .remove(tombstoneKey(canonicalCol, cleanId))
            .putStringSet(KEY_PENDING_CLOUD_DELETES, pending)
            .apply()
    }

    fun getDeletedTimestamp(context: Context, collection: String, id: String): Long {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return 0L
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        return context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            .getLong(tombstoneKey(canonicalCol, cleanId), 0L)
    }

    fun countTombstones(context: Context, collection: String): Int {
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefix = "del_${canonicalCol}_"
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        return prefs.all.entries.count { (k, v) -> k.startsWith(prefix) && v is Long && v > 0L }
    }

    fun clearCollectionTombstones(context: Context, collections: Set<String> = emptySet()): Int {
        val canonicalTargets = collections
            .map { col -> if (col == "reports") "service_reports" else col.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val clearAll = canonicalTargets.isEmpty()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var removed = 0
        for ((k, v) in prefs.all) {
            if (!k.startsWith("del_") || v !is Long || v <= 0L) continue
            val matches = if (clearAll) {
                true
            } else {
                canonicalTargets.any { col -> k.startsWith("del_${col}_") }
            }
            if (matches) {
                editor.remove(k)
                removed++
            }
        }
        val existingPending = prefs.getStringSet(KEY_PENDING_CLOUD_DELETES, emptySet()) ?: emptySet()
        val keptPending = if (clearAll) {
            removed = maxOf(removed, existingPending.size)
            mutableSetOf()
        } else {
            existingPending.filterTo(mutableSetOf()) { entry ->
                val col = entry.substringBefore('|', "")
                if (col in canonicalTargets) {
                    removed++
                    false
                } else {
                    true
                }
            }
        }
        editor.putStringSet(KEY_PENDING_CLOUD_DELETES, keptPending)
        editor.putLong(KEY_SERVER_REVISION, maxOf(System.currentTimeMillis(), prefs.getLong(KEY_SERVER_REVISION, 0L) + 1L))
        editor.commit()
        return removed
    }

    fun getRecentDeletedIds(context: Context, collection: String, limit: Int = 200): List<String> {
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefix = "del_${canonicalCol}_"
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        return prefs.all.entries
            .mapNotNull { (k, v) ->
                if (k.startsWith(prefix) && v is Long && v > 0L) {
                    val id = k.removePrefix(prefix).trim()
                    if (id.isNotEmpty()) id to v else null
                } else null
            }
            .sortedByDescending { it.second }
            .take(limit.coerceAtLeast(0))
            .map { it.first }
    }

    fun getPendingCloudDeletes(context: Context): List<Pair<String, String>> {
        val raw = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_PENDING_CLOUD_DELETES, emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            val idx = entry.indexOf('|')
            if (idx <= 0 || idx >= entry.length - 1) null
            else entry.substring(0, idx) to entry.substring(idx + 1)
        }
    }

    fun markCloudDeleteSynced(context: Context, collection: String, id: String) {
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val pending = (prefs.getStringSet(KEY_PENDING_CLOUD_DELETES, emptySet()) ?: emptySet()).toMutableSet()
        if (pending.remove("$canonicalCol|${id.trim()}")) {
            prefs.edit().putStringSet(KEY_PENDING_CLOUD_DELETES, pending).apply()
        }
    }

    private fun dirtySetKey(collection: String): String {
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        return "dirty_ids_$canonicalCol"
    }

    fun markEntityCloudDirty(context: Context, collection: String, id: String) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val key = dirtySetKey(collection)
        val updated = (prefs.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()
        updated.add(cleanId)
        prefs.edit().putStringSet(key, updated).commit()
    }

    fun clearEntityCloudDirty(context: Context, collection: String, id: String) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val key = dirtySetKey(collection)
        val existing = prefs.getStringSet(key, emptySet()) ?: emptySet()
        if (cleanId !in existing) return
        val updated = existing.toMutableSet()
        updated.remove(cleanId)
        prefs.edit().putStringSet(key, updated).commit()
    }

    fun getDirtyCloudEntityIds(context: Context, collection: String): Set<String> {
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        return (prefs.getStringSet(dirtySetKey(collection), emptySet()) ?: emptySet()).toSet()
    }

    fun isEntityCloudDirty(context: Context, collection: String, id: String): Boolean {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return false
        return cleanId in getDirtyCloudEntityIds(context, collection)
    }

    fun getAllDirtyCloudEntityCount(context: Context): Int {
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        var total = 0
        for ((k, v) in prefs.all) {
            if (k.startsWith("dirty_ids_") && v is Set<*>) {
                total += v.size
            }
        }
        return total
    }

    private fun confirmedCloudKey(uid: String, collection: String): String {
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        return "confirmed_cloud_${uid.trim()}_$canonicalCol"
    }

    fun getConfirmedCloudIds(context: Context, uid: String, collection: String): Set<String> {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return emptySet()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        return (prefs.getStringSet(confirmedCloudKey(cleanUid, collection), emptySet()) ?: emptySet()).toSet()
    }

    fun isCloudConfirmedId(context: Context, uid: String, collection: String, vararg ids: String): Boolean {
        val confirmed = getConfirmedCloudIds(context, uid, collection)
        if (confirmed.isEmpty()) return false
        return ids.any { raw ->
            val clean = raw.trim()
            clean.isNotEmpty() && clean in confirmed
        }
    }

    fun addCloudConfirmedIds(context: Context, uid: String, collection: String, ids: Collection<String>) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty() || ids.isEmpty()) return
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val key = confirmedCloudKey(cleanUid, collection)
        synchronized(this) {
            val existing = (prefs.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()
            var changed = false
            for (raw in ids) {
                val clean = raw.trim()
                if (clean.isNotEmpty() && existing.add(clean)) {
                    changed = true
                }
            }
            if (changed) {
                prefs.edit().putStringSet(key, existing).commit()
            }
        }
    }

    fun replaceCloudConfirmedIds(context: Context, uid: String, collection: String, ids: Collection<String>) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        val key = confirmedCloudKey(cleanUid, collection)
        synchronized(this) {
            val cleaned = ids.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            prefs.edit().putStringSet(key, cleaned).commit()
        }
    }

    fun removeCloudConfirmedId(context: Context, collection: String, id: String, uid: String? = null) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val canonicalCol = if (collection == "reports") "service_reports" else collection.trim()
        val prefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        synchronized(this) {
            val editor = prefs.edit()
            var changed = false
            if (!uid.isNullOrBlank()) {
                val key = confirmedCloudKey(uid, canonicalCol)
                val existing = (prefs.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()
                if (existing.remove(cleanId)) {
                    editor.putStringSet(key, existing)
                    changed = true
                }
            } else {
                val suffix = "_$canonicalCol"
                for ((k, v) in prefs.all) {
                    if (k.startsWith("confirmed_cloud_") && k.endsWith(suffix) && v is Set<*>) {
                        val updated = v.mapNotNull { it?.toString() }.toMutableSet()
                        if (updated.remove(cleanId)) {
                            editor.putStringSet(k, updated)
                            changed = true
                        }
                    }
                }
            }
            if (changed) editor.commit()
        }
    }

    /**
     * Forces a SQLite WAL checkpoint so all recent transactions are flushed from -wal into the main
     * database file prior to backups, app backgrounding, or OS upgrades.
     */
    fun checkpointDatabase(database: PoolDatabase) {
        runCatching {
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                if (cursor.moveToFirst()) {
                    // Consume checkpoint result row
                    cursor.getInt(0)
                }
            }
        }.onFailure { e ->
            Log.d(TAG, "WAL checkpoint skipped: ${e.message}")
        }
    }

    data class BackupStats(
        val customerCount: Int,
        val reportCount: Int,
        val invoiceCount: Int,
        val chemicalCount: Int,
        val technicianCount: Int,
        val timestamp: Long,
        val routeStopCount: Int = 0,
        val waterChemistryCount: Int = 0,
        val bodyOfWaterCount: Int = 0,
        val uploadedDeltaCount: Int = 0,
        val isIncrementalDelta: Boolean = false
    )

    private fun cloudBackupWatermarkKey(uid: String): String =
        "cloud_backup_watermark_${uid.trim()}"

    fun getCloudBackupWatermark(context: Context, uid: String): Long {
        if (uid.isBlank()) return 0L
        return context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            .getLong(cloudBackupWatermarkKey(uid), 0L)
    }

    fun saveCloudBackupWatermark(context: Context, uid: String, timestampMillis: Long) {
        if (uid.isBlank() || timestampMillis <= 0L) return
        context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(cloudBackupWatermarkKey(uid), timestampMillis)
            .apply()
    }

    fun clearCloudBackupWatermark(context: Context, uid: String) {
        if (uid.isBlank()) return
        context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(cloudBackupWatermarkKey(uid))
            .apply()
    }

    /**
     * Builds the full CRM snapshot JSON directly in memory without disk I/O.
     * Always redacts Stripe secretKey so credentials remain device-local.
     */
    suspend fun buildSnapshotJson(
        context: Context,
        database: PoolDatabase,
        bumpRevision: Boolean = false
    ): JSONObject = withContext(Dispatchers.IO) {
        val customers = database.customerDao().getAllCustomersDirect()
        val bodiesOfWater = database.bodyOfWaterDao().getAllBodiesDirect()
        val reports = database.serviceReportDao().getAllReportsDirect()
        val invoices = database.invoiceDao().getAllInvoicesDirect()
        val chemicals = database.chemicalDao().getAllChemicalsList()
        val technicians = database.technicianDao().getAllTechniciansDirect()
        val routeStops = database.routeStopDao().getAllStopsDirect()
        val stripeConfig = database.stripeConfigDao().getConfigDirect()
        val waterReadings = database.waterChemistryDao().getAllReadingsDirect()
        val poolEquipment = database.poolEquipmentDao().getAllEquipmentDirect()

        val revision = if (bumpRevision) {
            bumpRevision(context)
        } else {
            getRevision(context).takeIf { it > 0L } ?: System.currentTimeMillis()
        }
        JSONObject().apply {
            put("version", 2)
            put("timestamp", System.currentTimeMillis())
            put("revision", revision)
            put("appName", "Rainbow Pools")

                    // Customers
                    val custArray = JSONArray()
                    for (c in customers) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "customers", c.id), c.lastModified)) {
                            continue
                        }
                        custArray.put(JSONObject().apply {
                            put("id", c.id)
                            put("tenantId", c.tenantId)
                            put("name", c.name)
                            put("phone", c.phone)
                            put("email", c.email)
                            put("address", c.address)
                            put("latitude", c.latitude)
                            put("longitude", c.longitude)
                            put("gateCode", c.gateCode)
                            put("petWarning", c.petWarning)
                            put("poolGallons", c.poolGallons)
                            put("poolType", c.poolType)
                            put("surfaceType", c.surfaceType)
                            put("propertyType", c.propertyType)
                            put("commercialFacilityName", c.commercialFacilityName)
                            put("pumpRoomCode", c.pumpRoomCode)
                            put("equipmentNotes", c.equipmentNotes)
                            put("notes", c.notes)
                            put("monthlyRate", c.monthlyRate)
                            put("serviceDayOfWeek", c.serviceDayOfWeek)
                            put("stopOrder", c.stopOrder)
                            put("assignedTechnician", c.assignedTechnician)
                            put("isActive", c.isActive)
                            put("lastModified", c.lastModified)
                        })
                    }
                    put("customers", custArray)

                    // Bodies of Water (Residential & Commercial multi-body accounts)
                    val bodiesArray = JSONArray()
                    for (b in bodiesOfWater) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "bodies_of_water", b.id), b.lastModified)) {
                            continue
                        }
                        bodiesArray.put(JSONObject().apply {
                            put("id", b.id)
                            put("tenantId", b.tenantId)
                            put("customerId", b.customerId)
                            put("name", b.name)
                            put("waterType", b.waterType)
                            put("gallons", b.gallons)
                            put("surfaceType", b.surfaceType)
                            put("sanitizerType", b.sanitizerType)
                            put("targetPh", b.targetPh)
                            put("targetChlorine", b.targetChlorine)
                            put("minFlowRateGpm", b.minFlowRateGpm)
                            put("maxFilterPressurePsi", b.maxFilterPressurePsi)
                            put("requiresDailyLog", b.requiresDailyLog)
                            put("lastModified", b.lastModified)
                        })
                    }
                    put("bodies_of_water", bodiesArray)

                    // Pool Equipment (Digital Equipment Profiles)
                    val equipArray = JSONArray()
                    for (eq in poolEquipment) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "pool_equipment", eq.id), eq.lastModified)) {
                            continue
                        }
                        equipArray.put(JSONObject().apply {
                            put("id", eq.id)
                            put("tenantId", eq.tenantId)
                            put("customerId", eq.customerId)
                            put("category", eq.category)
                            put("manufacturer", eq.manufacturer)
                            put("modelNumber", eq.modelNumber)
                            put("serialNumber", eq.serialNumber)
                            put("voltage", eq.voltage)
                            put("horsepowerOrCapacity", eq.horsepowerOrCapacity)
                            put("additionalSpecs", eq.additionalSpecs)
                            put("notes", eq.notes)
                            put("replacementPartsJson", eq.replacementPartsJson)
                            put("maintenanceHistoryJson", eq.maintenanceHistoryJson)
                            put("photoUrisJson", eq.photoUrisJson)
                            put("aiScannedDataPlate", eq.aiScannedDataPlate)
                            put("lastModified", eq.lastModified)
                            if (eq.installDateMillis != null) put("installDateMillis", eq.installDateMillis)
                            if (eq.warrantyExpirationMillis != null) put("warrantyExpirationMillis", eq.warrantyExpirationMillis)
                        })
                    }
                    put("pool_equipment", equipArray)

                    // Reports
                    val repArray = JSONArray()
                    for (r in reports) {
                        val repTs = maxOf(r.lastModified, r.serviceTimestamp)
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "service_reports", r.id), repTs)) {
                            continue
                        }
                        repArray.put(JSONObject().apply {
                            put("id", r.id)
                            put("tenantId", r.tenantId)
                            put("customerId", r.customerId)
                            put("customerName", r.customerName)
                            put("address", r.address)
                            put("serviceTimestamp", r.serviceTimestamp)
                            put("technicianName", r.technicianName)
                            put("freeChlorine", r.freeChlorine)
                            put("totalChlorine", r.totalChlorine)
                            put("pH", r.pH)
                            put("totalAlkalinity", r.totalAlkalinity)
                            put("calciumHardness", r.calciumHardness)
                            put("cyanuricAcid", r.cyanuricAcid)
                            put("saltPpm", r.saltPpm)
                            put("waterTempF", r.waterTempF)
                            put("waterClarity", r.waterClarity)
                            put("liquidChlorineOz", r.liquidChlorineOz)
                            put("muriaticAcidOz", r.muriaticAcidOz)
                            put("trichlorTabsCount", r.trichlorTabsCount)
                            put("shockLbs", r.shockLbs)
                            put("bakingSodaLbs", r.bakingSodaLbs)
                            put("saltLbs", r.saltLbs)
                            put("algaecideOz", r.algaecideOz)
                            put("skimmerBasketsEmptied", r.skimmerBasketsEmptied)
                            put("pumpBasketEmptied", r.pumpBasketEmptied)
                            put("surfaceSkimmed", r.surfaceSkimmed)
                            put("wallsBrushed", r.wallsBrushed)
                            put("vacuumedOrRoboticChecked", r.vacuumedOrRoboticChecked)
                            put("filterBackwashed", r.filterBackwashed)
                            put("filterPressurePsi", r.filterPressurePsi)
                            put("flowRateGpm", r.flowRateGpm)
                            put("bodyOfWaterId", r.bodyOfWaterId)
                            put("bodyOfWaterName", r.bodyOfWaterName)
                            put("equipmentInspected", r.equipmentInspected)
                            put("gateLockedOnDeparture", r.gateLockedOnDeparture)
                            put("technicianNotes", r.technicianNotes)
                            put("photoProofLabel", r.photoProofLabel)
                            val compactPhotoUri = DatabaseScalingHelper.externalizeInlinePhotoToFileUri(
                                context = context,
                                rawUri = r.photoUri,
                                prefix = "rep_${r.id}"
                            )
                            put("photoUri", compactPhotoUri)
                            put("hasPhoto", compactPhotoUri.isNotBlank())
                            put("sentToCustomerTimestamp", r.sentToCustomerTimestamp ?: 0L)
                            put("lastModified", r.lastModified)
                        })
                    }
                    put("reports", repArray)

                    // Invoices
                    val invArray = JSONArray()
                    for (i in invoices) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "invoices", i.id), i.lastModified)) {
                            continue
                        }
                        invArray.put(JSONObject().apply {
                            put("id", i.id)
                            put("tenantId", i.tenantId)
                            put("invoiceNumber", i.invoiceNumber)
                            put("customerId", i.customerId)
                            put("customerName", i.customerName)
                            put("customerEmail", i.customerEmail)
                            put("amount", i.amount)
                            put("description", i.description)
                            put("issueDate", i.issueDate)
                            put("dueDate", i.dueDate)
                            put("status", i.status)
                            put("stripeCheckoutUrl", i.stripeCheckoutUrl)
                            put("stripePaymentIntentId", i.stripePaymentIntentId)
                            put("paymentMethod", i.paymentMethod)
                            put("paidDate", i.paidDate ?: 0L)
                            put("lastModified", i.lastModified)
                        })
                    }
                    put("invoices", invArray)

                    // Chemicals
                    val chemArray = JSONArray()
                    for (ch in chemicals) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "chemicals", ch.id), ch.lastRestocked)) {
                            continue
                        }
                        chemArray.put(JSONObject().apply {
                            put("id", ch.id)
                            put("tenantId", ch.tenantId)
                            put("name", ch.name)
                            put("category", ch.category)
                            put("quantity", ch.quantity)
                            put("unit", ch.unit)
                            put("reorderThreshold", ch.reorderThreshold)
                            put("location", ch.location)
                            put("unitCost", ch.unitCost)
                            put("lastRestocked", ch.lastRestocked)
                        })
                    }
                    put("chemicals", chemArray)

                    // Technicians
                    val techArray = JSONArray()
                    for (t in technicians) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "technicians", t.id), t.lastModified)) {
                            continue
                        }
                        techArray.put(JSONObject().apply {
                            put("id", t.id)
                            put("tenantId", t.tenantId)
                            put("name", t.name)
                            put("pin", t.pin)
                            put("phone", t.phone)
                            put("email", t.email)
                            put("truckNumber", t.truckNumber)
                            put("assignedDays", t.assignedDays)
                            put("isActive", t.isActive)
                            put("isLead", t.isLead)
                            put("homeAddress", t.homeAddress)
                            put("startLat", t.startLat ?: JSONObject.NULL)
                            put("startLon", t.startLon ?: JSONObject.NULL)
                            put("lastModified", t.lastModified)
                        })
                    }
                    put("technicians", techArray)

                    // Route Stops
                    val stopsArray = JSONArray()
                    for (s in routeStops) {
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "route_stops", s.id), s.lastModified)) {
                            continue
                        }
                        stopsArray.put(JSONObject().apply {
                            put("id", s.id)
                            put("tenantId", s.tenantId)
                            put("customerId", s.customerId)
                            put("dayOfWeek", s.dayOfWeek)
                            put("stopOrder", s.stopOrder)
                            put("isCompleted", s.isCompleted)
                            put("completedAt", s.completedAt ?: 0L)
                            put("notes", s.notes)
                            put("lastModified", s.lastModified)
                        })
                    }
                    put("route_stops", stopsArray)

                    // Stripe & Business Config
                    if (stripeConfig != null) {
                        put("stripe_config", JSONObject().apply {
                            put("id", stripeConfig.id)
                            put("tenantId", stripeConfig.tenantId)
                            put("stripeAccountId", stripeConfig.stripeAccountId)
                            put("publishableKey", stripeConfig.publishableKey)
                            put("secretKey", "")
                            put("isConnected", stripeConfig.isConnected)
                            put("isLiveMode", stripeConfig.isLiveMode)
                            put("autoInvoicingEnabled", stripeConfig.autoInvoicingEnabled)
                            put("sendReceiptOnPayment", stripeConfig.sendReceiptOnPayment)
                            put("biometricLockEnabled", stripeConfig.biometricLockEnabled)
                            put("masterPin", stripeConfig.masterPin)
                            put("companyName", stripeConfig.companyName)
                            put("companyEmail", stripeConfig.companyEmail)
                            put("companyPhone", stripeConfig.companyPhone)
                            put("lastModified", stripeConfig.lastModified)
                        })
                    }

                    // Standalone Water Chemistry Readings
                    val waterArray = JSONArray()
                    for (w in waterReadings) {
                        val waterTs = maxOf(w.lastModified, w.updatedAtMillis, w.createdAtMillis)
                        if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "water_chemistry_readings", w.id), waterTs)) {
                            continue
                        }
                        waterArray.put(JSONObject().apply {
                            put("id", w.id)
                            put("tenantId", w.tenantId)
                            put("userId", w.userId)
                            put("customerId", w.customerId)
                            put("customerName", w.customerName)
                            put("poolGallons", w.poolGallons)
                            put("poolType", w.poolType)
                            put("ph", w.ph)
                            put("freeChlorine", w.freeChlorine)
                            put("totalAlkalinity", w.totalAlkalinity)
                            put("technicianName", w.technicianName)
                            put("notes", w.notes)
                            put("statusSummary", w.statusSummary)
                            put("createdAtMillis", w.createdAtMillis)
                            put("updatedAtMillis", w.updatedAtMillis)
                            put("lastModified", w.lastModified)
                        })
                    }
                    put("water_chemistry_readings", waterArray)

                    // Company Chemical Parameters (Units & Targets)
                    val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                    val paramsJsonStr = companyPrefs.getString("chemical_parameters", null)
                    if (!paramsJsonStr.isNullOrBlank()) {
                        runCatching { JSONObject(paramsJsonStr) }.getOrNull()?.let {
                            put("company_parameters", it)
                        }
                    }

                    // Work Orders & Equipment Repairs (Desktop Admin + Sync)
                    // Always emit work_orders as a JSONArray (even when empty) so the Admin Website
                    // can reconcile any browser-side open work orders that have not yet reached Android.
                    val workOrdersStr = companyPrefs.getString("desktop_work_orders", null)
                    val workOrdersArr = if (!workOrdersStr.isNullOrBlank()) {
                        runCatching { JSONArray(workOrdersStr) }.getOrElse { JSONArray() }
                    } else {
                        JSONArray()
                    }
                    put("work_orders", workOrdersArr)
                    put("work_orders_updated_at", companyPrefs.getLong("desktop_work_orders_updated_at", revision))

                    // Route-wide Technician Notes & Status Updates (Synced with Admin Portal)
                    val routeNotesStr = companyPrefs.getString("desktop_route_notes", null)
                    val routeNotesArr = if (!routeNotesStr.isNullOrBlank()) {
                        runCatching { JSONArray(routeNotesStr) }.getOrElse { JSONArray() }
                    } else {
                        JSONArray()
                    }
                    put("route_notes", routeNotesArr)
                    put("route_notes_updated_at", companyPrefs.getLong("desktop_route_notes_updated_at", revision))

                    // Direct Funding (Zelle & Cash App)
                    val directFunding = DirectFundingPreferences.load(context, TenantConstants.FOUNDING_TENANT_ID)
                    put("direct_funding_config", JSONObject().apply {
                        put("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                        put("zelleHandle", directFunding.zelleHandle)
                        put("cashAppTag", directFunding.cashAppTag)
                        put("defaultPaymentMethod", directFunding.defaultPaymentMethod)
                    })

                    // Weekly Route Targets
                    put("weekly_targets", JSONObject().apply {
                        put("dailyPoolTarget", companyPrefs.getInt("weekly_daily_pool_target", 4))
                        put("weeklyTargetMode", companyPrefs.getString("weekly_target_mode", "DAILY_GOAL") ?: "DAILY_GOAL")
                        put("includeSaturday", companyPrefs.getBoolean("weekly_include_saturday", false))
                    })

                    // Enterprise Platform Upgrades Suite (Hurricane, Compliance, Training, Comms, Integrations, Docs)
                    val platformUpgradesRaw = PlatformUpgradesStore.exportAllJson(context)
                    if (platformUpgradesRaw.isNotBlank() && platformUpgradesRaw != "{}") {
                        runCatching { JSONObject(platformUpgradesRaw) }.getOrNull()?.let {
                            put("platform_upgrades", it)
                        }
                    }

                    // Server-side deletion tombstones so Desktop tabs drop phone-deleted records cleanly
                    val tombstonePrefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
                    val deletedTombstones = JSONObject()
                    for ((k, v) in tombstonePrefs.all) {
                        if (k.startsWith("del_") && v is Long && v > 0L) {
                            val parsed = parseTombstonePrefKey(k)
                            if (parsed != null) {
                                val (colName, docId) = parsed
                                deletedTombstones.put("$colName:$docId", v)
                                if (colName == "service_reports") {
                                    deletedTombstones.put("reports:$docId", v)
                                }
                            } else {
                                deletedTombstones.put(k.removePrefix("del_"), v)
                            }
                        }
                    }
                    put("deleted_tombstones", deletedTombstones)
                }
    }

    /**
     * Creates an automated, persistent JSON snapshot of all CRM data in private app storage.
     * Serialized via [fileMutex] and includes every entity & field in Room SQLite.
     */
    suspend fun createAutoBackup(
        context: Context,
        database: PoolDatabase,
        bumpRevision: Boolean = true,
        allowShrink: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            try {
                checkpointDatabase(database)
                val backupFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
                val rootJson = buildSnapshotJson(context, database, bumpRevision = bumpRevision)
                val isCompletelyEmpty =
                    (rootJson.optJSONArray("customers")?.length() ?: 0) == 0 &&
                        (rootJson.optJSONArray("reports")?.length() ?: 0) == 0 &&
                        (rootJson.optJSONArray("invoices")?.length() ?: 0) == 0 &&
                        (rootJson.optJSONArray("water_chemistry_readings")?.length() ?: 0) == 0
                if (isCompletelyEmpty && backupFile.exists() && backupFile.length() > 200) {
                    Log.w(TAG, "Skipping auto-backup because database is empty and an existing backup file exists.")
                    return@withLock backupFile
                }

                // Anti-shrink guard: refuse to clobber a healthy primary backup after a sudden >50% record drop
                if (!allowShrink && backupFile.exists() && backupFile.length() > 200) {
                    val prevJson = runCatching {
                        val raw = FileInputStream(backupFile).use { InputStreamReader(it, Charsets.UTF_8).readText() }
                        JSONObject(raw)
                    }.getOrNull()
                    if (prevJson != null && verifyBackupIntegrity(prevJson) && isSuspiciousShrink(prevJson, rootJson)) {
                        Log.w(TAG, "Anti-shrink guard blocked backup overwrite; preserving existing healthy snapshot.")
                        return@withLock backupFile
                    }
                }

                attachIntegrityEnvelope(rootJson)
                rotateRollingBackup(context, backupFile)

                currentCoroutineContext().ensureActive()
                val tempFile = File(context.filesDir, "$AUTO_BACKUP_FILE_NAME.tmp")
                FileOutputStream(tempFile).use { fos ->
                    fos.write(rootJson.toString(2).toByteArray(Charsets.UTF_8))
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
                currentCoroutineContext().ensureActive()
                if (!tempFile.renameTo(backupFile)) {
                    tempFile.copyTo(backupFile, overwrite = true)
                    tempFile.delete()
                }
                Log.i(TAG, "Successfully wrote verified auto-backup: ${backupFile.absolutePath} (${backupFile.length()} bytes)")
                backupFile
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error creating auto backup: ${e.message}", e)
                null
            }
        }
    }

    /**
     * Reads the persisted `work_orders` JSONArray string from the local auto-backup file (or newest
     * checksum-valid rolling archive slot if primary is missing/corrupted).
     */
    suspend fun readAutoBackupWorkOrdersJson(context: Context): String? = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            loadNewestValidBackupJson(context)?.second?.optJSONArray("work_orders")?.toString()
        }
    }

    /**
     * Automatically attempts to restore from the primary auto-backup or newest checksum-valid
     * rolling archive slot if the primary snapshot is missing or corrupted.
     */
    suspend fun restoreAutoBackup(context: Context, database: PoolDatabase): Boolean = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val found = loadNewestValidBackupJson(context)
            if (found == null) {
                Log.i(TAG, "No valid auto backup or rolling recovery snapshot found to restore.")
                return@withLock false
            }
            val (sourceFile, rootJson) = found
            try {
                Log.i(TAG, "Restoring database from verified snapshot: ${sourceFile.name}")
                restoreFromJson(context, database, rootJson)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore from ${sourceFile.name}: ${e.message}", e)
                false
            }
        }
    }

    /**
     * Computes live database durability and backup integrity telemetry for the Control Center.
     */
    suspend fun getDatabaseHealthSnapshot(
        context: Context,
        database: PoolDatabase
    ): DatabaseHealthSnapshot = withContext(Dispatchers.IO) {
        val quickCheckOk = PoolDatabase.verifyDatabaseIntegrity(database)
        val walMode = PoolDatabase.isWalModeActive(database)
        fileMutex.withLock {
            val primaryFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
            val rollingCount = (1..MAX_ROLLING_BACKUP_SLOTS).count { slot ->
                val f = rollingBackupSlotFile(context, slot)
                f.exists() && f.length() > 0L
            }
            if (!primaryFile.exists() || primaryFile.length() == 0L) {
                return@withLock DatabaseHealthSnapshot(
                    quickCheckOk = quickCheckOk,
                    walMode = walMode,
                    lastVerifiedBackupMillis = 0L,
                    rollingSnapshotCount = rollingCount,
                    primaryChecksumSha256 = "",
                    primaryFileBytes = 0L,
                    primaryCustomerCount = 0,
                    primaryInvoiceCount = 0,
                    primaryReportCount = 0,
                    primaryChecksumValid = false
                )
            }
            val parsed = runCatching {
                val raw = FileInputStream(primaryFile).use { InputStreamReader(it, Charsets.UTF_8).readText() }
                JSONObject(raw)
            }.getOrNull()
            if (parsed == null) {
                return@withLock DatabaseHealthSnapshot(
                    quickCheckOk = quickCheckOk,
                    walMode = walMode,
                    lastVerifiedBackupMillis = primaryFile.lastModified(),
                    rollingSnapshotCount = rollingCount,
                    primaryChecksumSha256 = "",
                    primaryFileBytes = primaryFile.length(),
                    primaryCustomerCount = 0,
                    primaryInvoiceCount = 0,
                    primaryReportCount = 0,
                    primaryChecksumValid = false
                )
            }
            DatabaseHealthSnapshot(
                quickCheckOk = quickCheckOk,
                walMode = walMode,
                lastVerifiedBackupMillis = parsed.optLong(KEY_BACKUP_SAVED_AT, primaryFile.lastModified()),
                rollingSnapshotCount = rollingCount,
                primaryChecksumSha256 = parsed.optString(KEY_INTEGRITY_SHA256, ""),
                primaryFileBytes = primaryFile.length(),
                primaryCustomerCount = parsed.optJSONArray("customers")?.length() ?: 0,
                primaryInvoiceCount = parsed.optJSONArray("invoices")?.length() ?: 0,
                primaryReportCount = parsed.optJSONArray("reports")?.length() ?: 0,
                primaryChecksumValid = verifyBackupIntegrity(parsed)
            )
        }
    }

    /**
     * Post-update non-destructive reconciliation between the persistent auto-backup file
     * and Room SQLite for billing & invoicing (invoices, stripe_config, work_orders, and
     * any missing customer referenced by invoices). Never overwrites newer local SQLite rows
     * or resurrects tombstoned records.
     */
    suspend fun mergeBillingFromAutoBackupAfterUpdate(
        context: Context,
        database: PoolDatabase
    ): Int = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val backupFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
            if (!backupFile.exists() || backupFile.length() == 0L) return@withLock 0

            try {
                val jsonString = FileInputStream(backupFile).use { fis ->
                    InputStreamReader(fis, Charsets.UTF_8).readText()
                }
                val rootJson = JSONObject(jsonString)
                var mergedCount = 0

                // 1. Restore any missing/newer invoices from backup (preserving local PAID & newer SQL edits)
                val referencedCustomerIds = mutableSetOf<String>()
                if (rootJson.has("invoices")) {
                    val invArray = rootJson.getJSONArray("invoices")
                    val toInsert = mutableListOf<Invoice>()
                    for (idx in 0 until invArray.length()) {
                        val obj = invArray.optJSONObject(idx) ?: continue
                        val id = obj.optString("id", "").trim()
                        if (id.isEmpty()) continue
                        val incomingMod = obj.optLong("lastModified", 0L)
                        val delTs = getDeletedTimestamp(context, "invoices", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue

                        val parsedIssue = obj.optLong("issueDate", 0L).takeIf { it > 0L }
                            ?: obj.optLong("issuedTimestamp", 0L).takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                        val parsedDue = obj.optLong("dueDate", 0L).takeIf { it > 0L }
                            ?: obj.optLong("dueDateTimestamp", 0L).takeIf { it > 0L }
                            ?: (parsedIssue + 86400000L * 14)
                        val parsedPaid = obj.optLong("paidDate", 0L).takeIf { it > 0L }
                            ?: obj.optLong("paidTimestamp", 0L).takeIf { it > 0L }
                        val parsedPi = obj.optString("stripePaymentIntentId", "").ifBlank {
                            obj.optString("stripeChargeId", "")
                        }
                        val incomingStatus = obj.optString("status", "PENDING").ifBlank { "PENDING" }
                        val effectiveMod = incomingMod.takeIf { it > 0L } ?: parsedPaid ?: parsedIssue

                        val existing = database.invoiceDao().getInvoiceById(id)
                        if (existing != null) {
                            if (existing.lastModified >= effectiveMod) continue
                            if (existing.syncStatus != SyncStatus.SYNCED && existing.lastModified >= effectiveMod) continue
                            if (existing.status.equals("PAID", ignoreCase = true) &&
                                !incomingStatus.equals("PAID", ignoreCase = true) &&
                                existing.lastModified >= effectiveMod
                            ) {
                                continue
                            }
                        }
                        val custId = obj.optString("customerId", "").trim()
                        if (custId.isNotEmpty()) referencedCustomerIds.add(custId)

                        toInsert.add(
                            Invoice(
                                id = id,
                                tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                                    .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                                invoiceNumber = obj.optString("invoiceNumber", "INV-${1000 + idx}"),
                                customerId = custId,
                                customerName = obj.optString("customerName", ""),
                                customerEmail = obj.optString("customerEmail", ""),
                                amount = obj.optDouble("amount", 160.0),
                                issueDate = parsedIssue,
                                dueDate = parsedDue,
                                status = incomingStatus,
                                description = obj.optString("description", "Monthly Pool Service"),
                                stripeCheckoutUrl = obj.optString("stripeCheckoutUrl", ""),
                                stripePaymentIntentId = parsedPi,
                                paymentMethod = obj.optString("paymentMethod", DirectFundingConfig.DEFAULT_PAYMENT_METHOD),
                                paidDate = parsedPaid,
                                syncStatus = SyncStatus.PENDING_SYNC,
                                lastModified = effectiveMod
                            )
                        )
                    }
                    if (toInsert.isNotEmpty()) {
                        database.invoiceDao().insertInvoices(toInsert)
                        mergedCount += toInsert.size
                    }
                }

                // 2. Ensure any customer referenced by a restored invoice exists locally
                if (referencedCustomerIds.isNotEmpty() && rootJson.has("customers")) {
                    val custArray = rootJson.getJSONArray("customers")
                    val missingCusts = mutableListOf<Customer>()
                    for (idx in 0 until custArray.length()) {
                        val obj = custArray.optJSONObject(idx) ?: continue
                        val id = obj.optString("id", "").trim()
                        if (id !in referencedCustomerIds) continue
                        if (database.customerDao().getCustomerById(id) != null) continue
                        val incomingMod = obj.optLong("lastModified", 0L)
                        val delTs = getDeletedTimestamp(context, "customers", id)
                        if (delTs > 0L && (incomingMod <= 0L || delTs >= incomingMod)) continue
                        missingCusts.add(
                            Customer(
                                id = id,
                                tenantId = obj.optString("tenantId", com.example.data.model.TenantConstants.FOUNDING_TENANT_ID)
                                    .ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID },
                                name = obj.optString("name", "Unnamed Customer"),
                                phone = obj.optString("phone", ""),
                                email = obj.optString("email", ""),
                                address = obj.optString("address", ""),
                                latitude = obj.optDouble("latitude", 27.9506),
                                longitude = obj.optDouble("longitude", -82.4572),
                                gateCode = obj.optString("gateCode", ""),
                                petWarning = obj.optString("petWarning", ""),
                                poolGallons = obj.optInt("poolGallons", 15000),
                                poolType = obj.optString("poolType", "Chlorine"),
                                surfaceType = obj.optString("surfaceType", "Plaster"),
                                propertyType = obj.optString("propertyType", com.example.data.model.PropertyType.RESIDENTIAL.name)
                                    .ifBlank { com.example.data.model.PropertyType.RESIDENTIAL.name },
                                commercialFacilityName = obj.optString("commercialFacilityName", ""),
                                pumpRoomCode = obj.optString("pumpRoomCode", ""),
                                equipmentNotes = obj.optString("equipmentNotes", ""),
                                notes = obj.optString("notes", ""),
                                monthlyRate = obj.optDouble("monthlyRate", 160.0),
                                serviceDayOfWeek = obj.optString("serviceDayOfWeek", "Monday"),
                                stopOrder = obj.optInt("stopOrder", idx + 1),
                                assignedTechnician = obj.optString("assignedTechnician", "Robert Offenbacker"),
                                isActive = obj.optBoolean("isActive", true),
                                syncStatus = SyncStatus.PENDING_SYNC,
                                lastModified = incomingMod.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                    }
                    if (missingCusts.isNotEmpty()) {
                        database.customerDao().insertCustomers(missingCusts)
                        mergedCount += missingCusts.size
                    }
                }

                // 3. Reconcile Stripe & Billing configuration if missing or backup is strictly newer
                if (rootJson.has("stripe_config")) {
                    val obj = rootJson.optJSONObject("stripe_config")
                    if (obj != null) {
                        val incomingMod = obj.optLong("lastModified", rootJson.optLong("timestamp", 0L))
                        val existingStripe = database.stripeConfigDao().getConfigDirect()
                        val shouldApply = existingStripe == null ||
                            (incomingMod > 0L && incomingMod > existingStripe.lastModified && existingStripe.syncStatus == SyncStatus.SYNCED)
                        if (shouldApply) {
                            database.stripeConfigDao().insertConfig(
                                StripeConfig(
                                    id = obj.optInt("id", 1),
                                    stripeAccountId = obj.optString("stripeAccountId", "acct_1N9PoolPro789"),
                                    publishableKey = obj.optString("publishableKey", ""),
                                    secretKey = obj.optString("secretKey", "").ifBlank { existingStripe?.secretKey.orEmpty() },
                                    isConnected = obj.optBoolean("isConnected", true),
                                    isLiveMode = obj.optBoolean("isLiveMode", false),
                                    autoInvoicingEnabled = obj.optBoolean("autoInvoicingEnabled", true),
                                    sendReceiptOnPayment = obj.optBoolean("sendReceiptOnPayment", true),
                                    biometricLockEnabled = obj.optBoolean("biometricLockEnabled", false),
                                    masterPin = obj.optString("masterPin", "").ifBlank { existingStripe?.masterPin?.ifBlank { "1234" } ?: "1234" },
                                    companyName = obj.optString("companyName", "Rainbow Pools"),
                                    companyEmail = obj.optString("companyEmail", "service@rainbowpools.com"),
                                    companyPhone = obj.optString("companyPhone", "(555) 438-7665"),
                                    syncStatus = SyncStatus.PENDING_SYNC,
                                    lastModified = incomingMod.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                            )
                            mergedCount += 1
                        }
                    }
                }

                // 4. Reconcile billable Work Orders if missing or backup has a newer work_orders_updated_at
                if (rootJson.has("work_orders")) {
                    val workArr = rootJson.optJSONArray("work_orders")
                    if (workArr != null) {
                        val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                        val existingWo = companyPrefs.getString("desktop_work_orders", null)
                        val existingUpdatedAt = companyPrefs.getLong("desktop_work_orders_updated_at", 0L)
                        val backupUpdatedAt = rootJson.optLong("work_orders_updated_at", rootJson.optLong("timestamp", 0L))
                        if (existingWo.isNullOrBlank() || (backupUpdatedAt > existingUpdatedAt && backupUpdatedAt > 0L)) {
                            companyPrefs.edit()
                                .putString("desktop_work_orders", workArr.toString())
                                .putLong("desktop_work_orders_updated_at", backupUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
                                .commit()
                            mergedCount += 1
                        }
                    }
                }

                // 5. Reconcile Route-Wide Notes & Status Updates
                if (rootJson.has("route_notes")) {
                    val notesArr = rootJson.optJSONArray("route_notes")
                    if (notesArr != null) {
                        val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                        val existingNotes = companyPrefs.getString("desktop_route_notes", null)
                        val existingUpdatedAt = companyPrefs.getLong("desktop_route_notes_updated_at", 0L)
                        val backupUpdatedAt = rootJson.optLong("route_notes_updated_at", rootJson.optLong("timestamp", 0L))
                        if (existingNotes.isNullOrBlank() || (backupUpdatedAt > existingUpdatedAt && backupUpdatedAt > 0L)) {
                            companyPrefs.edit()
                                .putString("desktop_route_notes", notesArr.toString())
                                .putLong("desktop_route_notes_updated_at", backupUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
                                .commit()
                            mergedCount += 1
                        }
                    }
                }

                mergedCount
            } catch (e: Exception) {
                Log.w(TAG, "Post-update billing backup merge warning: ${e.message}")
                0
            }
        }
    }

    /**
     * Post-update non-destructive reconciliation of ALL CRM entities (customers, bodies of water,
     * service reports, invoices, chemical inventory, technicians, route stops, water chemistry,
     * Stripe/direct funding config, weekly targets, company parameters, work orders, and route notes).
     * Never overwrites newer local SQLite rows or resurrects tombstoned deletions.
     */
    suspend fun mergeAllFromAutoBackupAfterUpdate(
        context: Context,
        database: PoolDatabase
    ): Int = withContext(Dispatchers.IO) {
        val billingCount = mergeBillingFromAutoBackupAfterUpdate(context, database)
        val extraMerged = fileMutex.withLock {
            val backupFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
            if (!backupFile.exists() || backupFile.length() == 0L) return@withLock 0
            try {
                val jsonString = FileInputStream(backupFile).use { fis ->
                    InputStreamReader(fis, Charsets.UTF_8).readText()
                }
                val rootJson = JSONObject(jsonString)
                // Re-use timestamp-safe merge so newer SQLite rows ALWAYS win over older auto-backup
                if (restoreFromJson(context, database, rootJson, preserveNewerLocal = true, markDirtyOnAdopt = true)) 1 else 0
            } catch (e: Exception) {
                Log.w(TAG, "Post-update full backup merge warning: ${e.message}")
                0
            }
        }
        billingCount + extraMerged
    }

    /**
     * Restores entities into the database from a JSONObject.
     */
    internal suspend fun restoreFromJson(
        context: Context,
        database: PoolDatabase,
        rootJson: JSONObject,
        preserveNewerLocal: Boolean = false,
        markDirtyOnAdopt: Boolean = preserveNewerLocal
    ): Boolean {
        var restoredCount = 0

        // Admin Website explicit priority edits: any ID/section actively edited in the Admin Website
        // ALWAYS wins over local/phone timestamps (eliminating clock skew and guaranteeing zero lost web edits).
        val priorityEditsObj = rootJson.optJSONObject("priority_edits")
        fun priorityIdSet(vararg keys: String): Set<String> {
            if (priorityEditsObj == null) return emptySet()
            val out = mutableSetOf<String>()
            for (k in keys) {
                val arr = priorityEditsObj.optJSONArray(k) ?: continue
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) out.add(v)
                }
            }
            return out
        }
        val priorityCustomers = priorityIdSet("customers")
        val priorityBodiesOfWater = priorityIdSet("bodies_of_water")
        val priorityPoolEquipment = priorityIdSet("pool_equipment")
        val priorityReports = priorityIdSet("reports", "service_reports")
        val priorityInvoices = priorityIdSet("invoices")
        val priorityChemicals = priorityIdSet("chemicals")
        val priorityTechnicians = priorityIdSet("technicians")
        val priorityRouteStops = priorityIdSet("route_stops")
        val priorityWater = priorityIdSet("water_chemistry_readings")
        val priorityWorkOrders = priorityIdSet("work_orders")
        val priorityRouteNotes = priorityIdSet("route_notes")
        val priorityStripeConfig = priorityEditsObj?.optBoolean("stripe_config", false) == true
        val priorityCompanyParams = priorityEditsObj?.optBoolean("company_parameters", false) == true

        // Apply all Room SQLite deletions and table merges inside a single atomic transaction
        // with pre-fetched ID maps (eliminates thousands of N+1 queries and intermediate Flow emissions).
        val incomingDeletedIds = mutableMapOf<String, Set<String>>()
        database.withTransaction {
            // Apply incoming deletions FIRST so deleted IDs have fresh tombstones before array merges
            val deletedObj = rootJson.optJSONObject("deleted")
            if (deletedObj != null) {
                fun JSONArray?.toIdList(): List<String> {
                    if (this == null) return emptyList()
                    return (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
                }
                val delCusts = deletedObj.optJSONArray("customers").toIdList()
                incomingDeletedIds["customers"] = delCusts.toSet()
                for (id in delCusts) {
                    recordDeletion(context, "customers", id)
                    database.customerDao().getCustomerById(id)?.let {
                        database.customerDao().deleteCustomer(it)
                        restoredCount += 1
                    }
                }
                val delTechs = deletedObj.optJSONArray("technicians").toIdList()
                incomingDeletedIds["technicians"] = delTechs.toSet()
                for (id in delTechs) {
                    recordDeletion(context, "technicians", id)
                    database.technicianDao().getTechnicianById(id)?.let {
                        database.technicianDao().deleteTechnician(it)
                        restoredCount += 1
                    }
                }
                val delChems = deletedObj.optJSONArray("chemicals").toIdList()
                incomingDeletedIds["chemicals"] = delChems.toSet()
                for (id in delChems) {
                    recordDeletion(context, "chemicals", id)
                    database.chemicalDao().getChemicalById(id)?.let {
                        database.chemicalDao().deleteChemical(it)
                        restoredCount += 1
                    }
                }
                val delInvs = deletedObj.optJSONArray("invoices").toIdList()
                incomingDeletedIds["invoices"] = delInvs.toSet()
                for (id in delInvs) {
                    recordDeletion(context, "invoices", id)
                    database.invoiceDao().getInvoiceById(id)?.let { inv ->
                        if (MonthlyBillingPlanner.isMonthlyServiceInvoice(inv) && inv.customerId.isNotBlank()) {
                            val (year, month) = MonthlyBillingPlanner.invoiceBillingYearMonth(inv)
                            val canonicalId = MonthlyBillingPlanner.canonicalMonthlyInvoiceId(inv.customerId, year, month)
                            if (canonicalId != inv.id) {
                                recordDeletion(context, "invoices", canonicalId)
                            }
                        }
                        database.invoiceDao().deleteInvoice(inv)
                        restoredCount += 1
                    }
                }
                val delReps = deletedObj.optJSONArray("service_reports").toIdList() + deletedObj.optJSONArray("reports").toIdList()
                incomingDeletedIds["service_reports"] = delReps.toSet()
                for (id in delReps) {
                    recordDeletion(context, "service_reports", id)
                    database.serviceReportDao().getReportById(id)?.let {
                        database.serviceReportDao().deleteReport(it)
                        restoredCount += 1
                    }
                }
                val delStops = deletedObj.optJSONArray("route_stops").toIdList()
                incomingDeletedIds["route_stops"] = delStops.toSet()
                for (id in delStops) {
                    recordDeletion(context, "route_stops", id)
                    database.routeStopDao().getStopById(id)?.let {
                        database.routeStopDao().deleteStop(it)
                        restoredCount += 1
                    }
                }
                val delWater = deletedObj.optJSONArray("water_chemistry_readings").toIdList()
                incomingDeletedIds["water_chemistry_readings"] = delWater.toSet()
                for (id in delWater) {
                    recordDeletion(context, "water_chemistry_readings", id)
                    database.waterChemistryDao().deleteReadingById(id)
                    restoredCount += 1
                }
                val delWorkOrders = deletedObj.optJSONArray("work_orders").toIdList()
                incomingDeletedIds["work_orders"] = delWorkOrders.toSet()
                for (id in delWorkOrders) {
                    if (getDeletedTimestamp(context, "work_orders", id) <= 0L) {
                        restoredCount += 1
                    }
                    recordDeletion(context, "work_orders", id, queueForCloud = false)
                }
                val delRouteNotes = deletedObj.optJSONArray("route_notes").toIdList()
                incomingDeletedIds["route_notes"] = delRouteNotes.toSet()
                for (id in delRouteNotes) {
                    if (getDeletedTimestamp(context, "route_notes", id) <= 0L) {
                        restoredCount += 1
                    }
                    recordDeletion(context, "route_notes", id, queueForCloud = false)
                }
                val delBodies = deletedObj.optJSONArray("bodies_of_water").toIdList()
                incomingDeletedIds["bodies_of_water"] = delBodies.toSet()
                for (id in delBodies) {
                    recordDeletion(context, "bodies_of_water", id)
                    database.bodyOfWaterDao().deleteBodyById(id)
                    restoredCount += 1
                }
            }

            var cachedCustomersById: MutableMap<String, Customer>? = null

            // Customers
            if (rootJson.has("customers")) {
                val custArray = rootJson.getJSONArray("customers")
                val existingCustMap = database.customerDao().getAllCustomersDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                cachedCustomersById = existingCustMap
                val custList = mutableListOf<Customer>()
                for (idx in 0 until custArray.length()) {
                    val obj = custArray.getJSONObject(idx)
                    val id = obj.optString("id", "cust_${System.currentTimeMillis()}_$idx")
                    if (incomingDeletedIds["customers"]?.contains(id) == true) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityCustomers
                    val existing = existingCustMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "customers", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "customers", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = Customer(
                        id = id,
                        tenantId = obj.optString("tenantId", com.example.data.model.TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID },
                        name = obj.optString("name", "Unnamed Customer"),
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        address = obj.optString("address", ""),
                        latitude = obj.optDouble("latitude", 27.9506),
                        longitude = obj.optDouble("longitude", -82.4572),
                        gateCode = obj.optString("gateCode", ""),
                        petWarning = obj.optString("petWarning", ""),
                        poolGallons = obj.optInt("poolGallons", 15000),
                        poolType = obj.optString("poolType", "Chlorine"),
                        surfaceType = obj.optString("surfaceType", "Plaster"),
                        propertyType = obj.optString("propertyType", PropertyType.RESIDENTIAL.name)
                            .ifBlank { PropertyType.RESIDENTIAL.name },
                        commercialFacilityName = obj.optString("commercialFacilityName", ""),
                        pumpRoomCode = obj.optString("pumpRoomCode", ""),
                        equipmentNotes = obj.optString("equipmentNotes", ""),
                        notes = obj.optString("notes", ""),
                        monthlyRate = obj.optDouble("monthlyRate", 160.0),
                        serviceDayOfWeek = obj.optString("serviceDayOfWeek", "Monday"),
                        stopOrder = obj.optInt("stopOrder", idx + 1),
                        assignedTechnician = obj.optString("assignedTechnician", "Robert Offenbacker"),
                        isActive = obj.optBoolean("isActive", true),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    custList.add(entity)
                    existingCustMap[id] = entity
                }
                if (custList.isNotEmpty()) {
                    database.customerDao().insertCustomers(custList)
                    restoredCount += custList.size
                }
            }

            // Bodies of Water (restored after customers so customerId foreign key is valid)
            if (rootJson.has("bodies_of_water")) {
                val bodyArray = rootJson.getJSONArray("bodies_of_water")
                val validCustomerIds: Set<String> = cachedCustomersById?.keys
                    ?: database.customerDao().getAllCustomersDirect().mapTo(HashSet()) { it.id }
                val existingBodyMap = database.bodyOfWaterDao().getAllBodiesDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val bodyList = mutableListOf<BodyOfWater>()
                for (idx in 0 until bodyArray.length()) {
                    val obj = bodyArray.getJSONObject(idx)
                    val id = obj.optString("id", "body_${System.currentTimeMillis()}_$idx").trim()
                    val custId = obj.optString("customerId", "").trim()
                    if (id.isEmpty() || custId.isEmpty()) continue
                    if (incomingDeletedIds["bodies_of_water"]?.contains(id) == true) continue
                    if (custId !in validCustomerIds) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityBodiesOfWater
                    val existing = existingBodyMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "bodies_of_water", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "bodies_of_water", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = BodyOfWater(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        customerId = custId,
                        name = obj.optString("name", "Main Pool").ifBlank { "Main Pool" },
                        waterType = obj.optString("waterType", "POOL").ifBlank { "POOL" },
                        gallons = obj.optInt("gallons", 15000).coerceAtLeast(100),
                        surfaceType = obj.optString("surfaceType", "Plaster"),
                        sanitizerType = obj.optString("sanitizerType", "Chlorine"),
                        targetPh = obj.optDouble("targetPh", 7.4),
                        targetChlorine = obj.optDouble("targetChlorine", 3.0),
                        minFlowRateGpm = obj.optDouble("minFlowRateGpm", 0.0),
                        maxFilterPressurePsi = obj.optDouble("maxFilterPressurePsi", 30.0),
                        requiresDailyLog = obj.optBoolean("requiresDailyLog", false),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    bodyList.add(entity)
                    existingBodyMap[id] = entity
                }
                if (bodyList.isNotEmpty()) {
                    database.bodyOfWaterDao().insertBodies(bodyList)
                    restoredCount += bodyList.size
                }
            }

            // Pool Equipment (restored after customers so customerId FK is valid)
            if (rootJson.has("pool_equipment")) {
                val equipArray = rootJson.getJSONArray("pool_equipment")
                val validCustomerIds: Set<String> = cachedCustomersById?.keys
                    ?: database.customerDao().getAllCustomersDirect().mapTo(HashSet()) { it.id }
                val existingEquipMap = database.poolEquipmentDao().getAllEquipmentDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val equipList = mutableListOf<PoolEquipment>()
                for (idx in 0 until equipArray.length()) {
                    val obj = equipArray.getJSONObject(idx)
                    val id = obj.optString("id", "eq_${System.currentTimeMillis()}_$idx").trim()
                    val custId = obj.optString("customerId", "").trim()
                    if (id.isEmpty() || custId.isEmpty()) continue
                    if (incomingDeletedIds["pool_equipment"]?.contains(id) == true) continue
                    if (custId !in validCustomerIds) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityPoolEquipment
                    val existing = existingEquipMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "pool_equipment", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "pool_equipment", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = PoolEquipment(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        customerId = custId,
                        category = obj.optString("category", EquipmentCategory.PUMP).ifBlank { EquipmentCategory.PUMP },
                        manufacturer = obj.optString("manufacturer", ""),
                        modelNumber = obj.optString("modelNumber", ""),
                        serialNumber = obj.optString("serialNumber", ""),
                        voltage = obj.optString("voltage", ""),
                        horsepowerOrCapacity = obj.optString("horsepowerOrCapacity", ""),
                        additionalSpecs = obj.optString("additionalSpecs", ""),
                        installDateMillis = if (obj.has("installDateMillis") && !obj.isNull("installDateMillis")) obj.optLong("installDateMillis") else null,
                        warrantyExpirationMillis = if (obj.has("warrantyExpirationMillis") && !obj.isNull("warrantyExpirationMillis")) obj.optLong("warrantyExpirationMillis") else null,
                        photoUrisJson = obj.optString("photoUrisJson", "[]"),
                        replacementPartsJson = obj.optString("replacementPartsJson", "[]"),
                        maintenanceHistoryJson = obj.optString("maintenanceHistoryJson", "[]"),
                        aiScannedDataPlate = obj.optBoolean("aiScannedDataPlate", false),
                        notes = obj.optString("notes", ""),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    equipList.add(entity)
                    existingEquipMap[id] = entity
                }
                if (equipList.isNotEmpty()) {
                    database.poolEquipmentDao().insertEquipmentList(equipList)
                    restoredCount += equipList.size
                }
            }

            // Reports (supports canonical "reports" and "service_reports" array keys)
            val repArray = rootJson.optJSONArray("reports") ?: rootJson.optJSONArray("service_reports")
            if (repArray != null) {
                val existingRepMap = database.serviceReportDao().getAllReportsDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val repList = mutableListOf<ServiceReport>()
                for (idx in 0 until repArray.length()) {
                    val obj = repArray.getJSONObject(idx)
                    val id = obj.optString("id", "rep_${System.currentTimeMillis()}_$idx")
                    if (incomingDeletedIds["service_reports"]?.contains(id) == true) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityReports
                    val existing = existingRepMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "service_reports", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "service_reports", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = ServiceReport(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        address = obj.optString("address", ""),
                        serviceTimestamp = obj.optLong("serviceTimestamp", System.currentTimeMillis()),
                        technicianName = obj.optString("technicianName", "Lead Technician"),
                        freeChlorine = obj.optDouble("freeChlorine", 3.0),
                        totalChlorine = obj.optDouble("totalChlorine", 3.0),
                        pH = obj.optDouble("pH", 7.4),
                        totalAlkalinity = obj.optInt("totalAlkalinity", 100),
                        calciumHardness = obj.optInt("calciumHardness", 250),
                        cyanuricAcid = obj.optInt("cyanuricAcid", 40),
                        saltPpm = obj.optInt("saltPpm", 3000),
                        waterTempF = obj.optInt("waterTempF", 78),
                        waterClarity = obj.optString("waterClarity", "Crystal Clear"),
                        liquidChlorineOz = obj.optDouble("liquidChlorineOz", 0.0),
                        muriaticAcidOz = obj.optDouble("muriaticAcidOz", 0.0),
                        trichlorTabsCount = obj.optInt("trichlorTabsCount", 0),
                        shockLbs = obj.optDouble("shockLbs", 0.0),
                        bakingSodaLbs = obj.optDouble("bakingSodaLbs", 0.0),
                        saltLbs = obj.optDouble("saltLbs", 0.0),
                        algaecideOz = obj.optDouble("algaecideOz", 0.0),
                        skimmerBasketsEmptied = obj.optBoolean("skimmerBasketsEmptied", true),
                        pumpBasketEmptied = obj.optBoolean("pumpBasketEmptied", true),
                        surfaceSkimmed = obj.optBoolean("surfaceSkimmed", true),
                        wallsBrushed = obj.optBoolean("wallsBrushed", true),
                        vacuumedOrRoboticChecked = obj.optBoolean("vacuumedOrRoboticChecked", true),
                        filterBackwashed = obj.optBoolean("filterBackwashed", false),
                        filterPressurePsi = obj.optInt("filterPressurePsi", 14),
                        flowRateGpm = obj.optDouble("flowRateGpm", 0.0),
                        bodyOfWaterId = obj.optString("bodyOfWaterId", ""),
                        bodyOfWaterName = obj.optString("bodyOfWaterName", ""),
                        equipmentInspected = obj.optBoolean("equipmentInspected", true),
                        gateLockedOnDeparture = obj.optBoolean("gateLockedOnDeparture", true),
                        technicianNotes = obj.optString("technicianNotes", ""),
                        photoProofLabel = obj.optString("photoProofLabel", "Water clear & gate secured"),
                        photoUri = run {
                            val rawUri = obj.optString("photoUri", "").trim()
                            val rawDataUrl = obj.optString("photoDataUrl", "").trim()
                            val preferred = when {
                                rawDataUrl.startsWith("data:image/", ignoreCase = true) -> rawDataUrl
                                rawUri.isNotBlank() -> rawUri
                                else -> existing?.photoUri.orEmpty()
                            }
                            DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, preferred, "rep_$id")
                        },
                        sentToCustomerTimestamp = obj.optLong("sentToCustomerTimestamp", 0L).takeIf { it > 0 },
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    repList.add(entity)
                    existingRepMap[id] = entity
                }
                if (repList.isNotEmpty()) {
                    database.serviceReportDao().insertReports(repList)
                    restoredCount += repList.size
                }
            }

            // Invoices (supports both canonical issueDate/dueDate/paidDate and legacy issuedTimestamp/dueDateTimestamp/paidTimestamp)
            if (rootJson.has("invoices")) {
                val invArray = rootJson.getJSONArray("invoices")
                val existingInvMap = database.invoiceDao().getAllInvoicesDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val invList = mutableListOf<Invoice>()
                for (idx in 0 until invArray.length()) {
                    val obj = invArray.getJSONObject(idx)
                    val id = obj.optString("id", "inv_${System.currentTimeMillis()}_$idx")
                    if (incomingDeletedIds["invoices"]?.contains(id) == true) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val incomingStatus = obj.optString("status", "PENDING").ifBlank { "PENDING" }
                    val isPriority = id in priorityInvoices
                    val existing = existingInvMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "invoices", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                        if (existing != null &&
                            !SyncTimestampPolicy.isSeededOrDefault(existing.lastModified) &&
                            existing.status.equals("PAID", ignoreCase = true) &&
                            !incomingStatus.equals("PAID", ignoreCase = true) &&
                            existing.lastModified >= incomingMod
                        ) {
                            continue
                        }
                    }
                    clearDeletion(context, "invoices", id)
                    val parsedIssue = obj.optLong("issueDate", 0L).takeIf { it > 0L }
                        ?: obj.optLong("issuedTimestamp", 0L).takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    val parsedDue = obj.optLong("dueDate", 0L).takeIf { it > 0L }
                        ?: obj.optLong("dueDateTimestamp", 0L).takeIf { it > 0L }
                        ?: (parsedIssue + 86400000L * 14)
                    val parsedPaid = (obj.optLong("paidDate", 0L).takeIf { it > 0L }
                        ?: obj.optLong("paidTimestamp", 0L).takeIf { it > 0L })
                    val parsedPi = obj.optString("stripePaymentIntentId", "").ifBlank {
                        obj.optString("stripeChargeId", "")
                    }
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = Invoice(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        invoiceNumber = obj.optString("invoiceNumber", "INV-${1000 + idx}"),
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        customerEmail = obj.optString("customerEmail", ""),
                        amount = obj.optDouble("amount", 160.0),
                        description = obj.optString("description", "Regular Pool Service"),
                        issueDate = parsedIssue,
                        dueDate = parsedDue,
                        status = incomingStatus,
                        stripeCheckoutUrl = obj.optString("stripeCheckoutUrl", ""),
                        stripePaymentIntentId = parsedPi,
                        paymentMethod = obj.optString("paymentMethod", DirectFundingConfig.DEFAULT_PAYMENT_METHOD),
                        paidDate = parsedPaid,
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    invList.add(entity)
                    existingInvMap[id] = entity
                }
                if (invList.isNotEmpty()) {
                    database.invoiceDao().insertInvoices(invList)
                    restoredCount += invList.size
                }
            }

            // Chemicals
            if (rootJson.has("chemicals")) {
                val chemArray = rootJson.getJSONArray("chemicals")
                val existingChemMap = database.chemicalDao().getAllChemicalsList()
                    .associateBy { it.id }
                    .toMutableMap()
                val chemList = mutableListOf<ChemicalEntity>()
                for (idx in 0 until chemArray.length()) {
                    val obj = chemArray.getJSONObject(idx)
                    val id = obj.optString("id", "chem_$idx")
                    if (incomingDeletedIds["chemicals"]?.contains(id) == true) continue
                    val incomingMod = maxOf(obj.optLong("lastRestocked", 0L), obj.optLong("lastModified", 0L))
                    val isPriority = id in priorityChemicals
                    val existing = existingChemMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "chemicals", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastRestocked,
                                incomingTs = incomingMod,
                                localUnsynced = isEntityCloudDirty(context, "chemicals", id)
                            )
                        ) continue
                    }
                    clearDeletion(context, "chemicals", id)
                    val effectiveRestocked = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastRestocked,
                        isPriorityIncoming = isPriority
                    )
                    val entity = ChemicalEntity(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        name = obj.optString("name", "Chemical"),
                        category = obj.optString("category", "General"),
                        quantity = obj.optDouble("quantity", 10.0),
                        unit = obj.optString("unit", "Gallons"),
                        reorderThreshold = obj.optDouble("reorderThreshold", 2.0),
                        location = obj.optString("location", "Truck #1"),
                        unitCost = if (obj.has("unitCost")) obj.optDouble("unitCost", existing?.unitCost ?: 0.0).coerceAtLeast(0.0) else (existing?.unitCost ?: 0.0),
                        lastRestocked = effectiveRestocked
                    )
                    chemList.add(entity)
                    existingChemMap[id] = entity
                    if (markDirtyOnAdopt || isPriority) {
                        markEntityCloudDirty(context, "chemicals", id)
                    }
                }
                if (chemList.isNotEmpty()) {
                    database.chemicalDao().insertChemicals(chemList)
                    restoredCount += chemList.size
                }
            }

            // Technicians
            if (rootJson.has("technicians")) {
                val techArray = rootJson.getJSONArray("technicians")
                val existingTechMap = database.technicianDao().getAllTechniciansDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val techList = mutableListOf<Technician>()
                for (idx in 0 until techArray.length()) {
                    val obj = techArray.getJSONObject(idx)
                    val id = obj.optString("id", "tech_$idx")
                    if (incomingDeletedIds["technicians"]?.contains(id) == true) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityTechnicians
                    val existingTech = existingTechMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "technicians", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existingTech?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = isEntityCloudDirty(context, "technicians", id)
                            )
                        ) continue
                    }
                    clearDeletion(context, "technicians", id)
                    val parsedLat = if (!obj.isNull("startLat")) obj.optDouble("startLat").takeIf { it.isFinite() } else null
                    val parsedLon = if (!obj.isNull("startLon")) obj.optDouble("startLon").takeIf { it.isFinite() } else null
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existingTech?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = Technician(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        name = obj.optString("name", "Technician"),
                        pin = obj.optString("pin", "1234"),
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        truckNumber = obj.optString("truckNumber", "Truck #1"),
                        assignedDays = obj.optString("assignedDays", "Monday"),
                        isActive = obj.optBoolean("isActive", true),
                        isLead = obj.optBoolean("isLead", false),
                        homeAddress = obj.optString("homeAddress", ""),
                        startLat = parsedLat,
                        startLon = parsedLon,
                        lastModified = effectiveMod
                    )
                    techList.add(entity)
                    existingTechMap[id] = entity
                    if (markDirtyOnAdopt || isPriority) {
                        markEntityCloudDirty(context, "technicians", id)
                    }
                }
                if (techList.isNotEmpty()) {
                    database.technicianDao().insertTechnicians(techList)
                    restoredCount += techList.size
                }
            }

            // Route Stops
            if (rootJson.has("route_stops")) {
                val stopsArray = rootJson.getJSONArray("route_stops")
                val existingStopMap = database.routeStopDao().getAllStopsDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val stopList = mutableListOf<RouteStop>()
                for (idx in 0 until stopsArray.length()) {
                    val obj = stopsArray.getJSONObject(idx)
                    val id = obj.optString("id", "stop_${System.currentTimeMillis()}_$idx")
                    if (incomingDeletedIds["route_stops"]?.contains(id) == true) continue
                    val incomingMod = obj.optLong("lastModified", 0L)
                    val isPriority = id in priorityRouteStops
                    val existing = existingStopMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "route_stops", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "route_stops", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val entity = RouteStop(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        customerId = obj.optString("customerId", ""),
                        dayOfWeek = obj.optString("dayOfWeek", "Monday"),
                        stopOrder = obj.optInt("stopOrder", idx + 1),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        completedAt = obj.optLong("completedAt", 0L).takeIf { it > 0 },
                        notes = obj.optString("notes", ""),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    stopList.add(entity)
                    existingStopMap[id] = entity
                }
                if (stopList.isNotEmpty()) {
                    database.routeStopDao().insertStops(stopList)
                    restoredCount += stopList.size
                }
            }

            // Stripe Config
            if (rootJson.has("stripe_config")) {
                val obj = rootJson.getJSONObject("stripe_config")
                val incomingMod = obj.optLong("lastModified", 0L)
                val existingStripe = database.stripeConfigDao().getConfigDirect()
                val shouldApplyStripe = !preserveNewerLocal || SyncTimestampPolicy.shouldAdoptIncoming(
                    localTs = existingStripe?.lastModified,
                    incomingTs = incomingMod,
                    localUnsynced = existingStripe != null && existingStripe.syncStatus != SyncStatus.SYNCED,
                    isPriorityIncoming = priorityStripeConfig
                )
                if (shouldApplyStripe) {
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existingStripe?.lastModified,
                        isPriorityIncoming = priorityStripeConfig
                    )
                    database.stripeConfigDao().insertConfig(
                        StripeConfig(
                            id = obj.optInt("id", 1),
                            tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                                .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                            stripeAccountId = obj.optString("stripeAccountId", "acct_1N9PoolPro789"),
                            publishableKey = obj.optString("publishableKey", ""),
                            secretKey = obj.optString("secretKey", "").ifBlank { existingStripe?.secretKey.orEmpty() },
                            isConnected = obj.optBoolean("isConnected", true),
                            isLiveMode = obj.optBoolean("isLiveMode", false),
                            autoInvoicingEnabled = obj.optBoolean("autoInvoicingEnabled", true),
                            sendReceiptOnPayment = obj.optBoolean("sendReceiptOnPayment", true),
                            biometricLockEnabled = obj.optBoolean("biometricLockEnabled", false),
                            masterPin = obj.optString("masterPin", "").ifBlank { existingStripe?.masterPin?.ifBlank { "1234" } ?: "1234" },
                            companyName = obj.optString("companyName", "Rainbow Pools"),
                            companyEmail = obj.optString("companyEmail", "service@rainbowpools.com"),
                            companyPhone = obj.optString("companyPhone", "(555) 438-7665"),
                            syncStatus = SyncStatus.PENDING_SYNC,
                            lastModified = effectiveMod
                        )
                    )
                    restoredCount += 1
                }
            }

            // Water Chemistry Readings
            if (rootJson.has("water_chemistry_readings")) {
                val waterArray = rootJson.getJSONArray("water_chemistry_readings")
                val existingWaterMap = database.waterChemistryDao().getAllReadingsDirect()
                    .associateBy { it.id }
                    .toMutableMap()
                val waterList = mutableListOf<WaterChemistryReadingEntity>()
                for (idx in 0 until waterArray.length()) {
                    val obj = waterArray.getJSONObject(idx)
                    val id = obj.optString("id", "chem_${System.currentTimeMillis()}_$idx")
                    if (incomingDeletedIds["water_chemistry_readings"]?.contains(id) == true) continue
                    val createdAt = obj.optLong("createdAtMillis", 0L)
                    val incomingMod = maxOf(
                        obj.optLong("lastModified", 0L),
                        obj.optLong("updatedAtMillis", 0L),
                        createdAt
                    )
                    val isPriority = id in priorityWater
                    val existing = existingWaterMap[id]
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "water_chemistry_readings", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.lastModified,
                                incomingTs = incomingMod,
                                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                            )
                        ) continue
                    }
                    clearDeletion(context, "water_chemistry_readings", id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(
                        incomingTs = incomingMod,
                        existingTs = existing?.lastModified,
                        isPriorityIncoming = isPriority
                    )
                    val effectiveCreatedAt = createdAt.takeIf { it > 0L } ?: existing?.createdAtMillis ?: effectiveMod
                    val entity = WaterChemistryReadingEntity(
                        id = id,
                        tenantId = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID },
                        userId = obj.optString("userId", ""),
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        poolGallons = obj.optInt("poolGallons", 15000),
                        poolType = obj.optString("poolType", "Chlorine"),
                        ph = obj.optDouble("ph", 7.4),
                        freeChlorine = obj.optDouble("freeChlorine", 3.0),
                        totalAlkalinity = obj.optInt("totalAlkalinity", 100),
                        technicianName = obj.optString("technicianName", ""),
                        notes = obj.optString("notes", ""),
                        statusSummary = obj.optString("statusSummary", "Balanced"),
                        createdAtMillis = effectiveCreatedAt,
                        updatedAtMillis = maxOf(obj.optLong("updatedAtMillis", 0L), effectiveCreatedAt, effectiveMod),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = effectiveMod
                    )
                    waterList.add(entity)
                    existingWaterMap[id] = entity
                }
                if (waterList.isNotEmpty()) {
                    database.waterChemistryDao().insertReadings(waterList)
                    restoredCount += waterList.size
                }
            }
        }

        // Company Chemical Parameters
        if (rootJson.has("company_parameters")) {
            val paramsObj = rootJson.optJSONObject("company_parameters")
            if (paramsObj != null) {
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val existingStr = companyPrefs.getString("chemical_parameters", null)
                val existingTs = runCatching {
                    existingStr?.let { JSONObject(it).optLong("lastUpdatedTimestamp", 0L) } ?: 0L
                }.getOrDefault(0L)
                val incomingTs = paramsObj.optLong("lastUpdatedTimestamp", 0L).coerceAtLeast(0L)
                val incomingIsUneditedDefault = incomingTs == 0L && existingTs > 0L && !existingStr.isNullOrBlank()
                val shouldApplyIncoming = when {
                    priorityCompanyParams -> true
                    !preserveNewerLocal -> true
                    existingStr.isNullOrBlank() -> true
                    incomingIsUneditedDefault -> false
                    incomingTs > existingTs -> true
                    incomingTs == existingTs && incomingTs > 0L -> paramsObj.toString() != existingStr
                    else -> false
                }
                if (shouldApplyIncoming) {
                    if (priorityCompanyParams) {
                        paramsObj.put("lastUpdatedTimestamp", maxOf(incomingTs, System.currentTimeMillis(), existingTs + 1L))
                    }
                    val normalizedJson = com.example.data.model.CompanyChemicalParameters
                        .fromJson(paramsObj.toString())
                        .toJson()
                    companyPrefs.edit()
                        .putString("chemical_parameters", normalizedJson)
                        .putBoolean("company_parameters_cloud_dirty", true)
                        .commit()
                    restoredCount += 1
                }
            }
        }

        // Work Orders & Equipment Repairs (ID-based merge so neither website nor phone ever drops work orders)
        if (rootJson.has("work_orders")) {
            val workArr = rootJson.optJSONArray("work_orders")
            if (workArr != null) {
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val localWorkStr = companyPrefs.getString("desktop_work_orders", null)
                val mergedById = LinkedHashMap<String, JSONObject>()
                val deletedWoIds = incomingDeletedIds["work_orders"].orEmpty()

                if (preserveNewerLocal && !localWorkStr.isNullOrBlank()) {
                    runCatching { JSONArray(localWorkStr) }.getOrNull()?.let { existingArr ->
                        for (i in 0 until existingArr.length()) {
                            val item = existingArr.optJSONObject(i) ?: continue
                            val id = item.optString("id", "").trim()
                            if (id.isNotEmpty() && id !in deletedWoIds) {
                                mergedById[id] = item
                            }
                        }
                    }
                }

                for (i in 0 until workArr.length()) {
                    val incoming = workArr.optJSONObject(i) ?: continue
                    val id = incoming.optString("id", "").trim().ifEmpty { "wo_${System.currentTimeMillis()}_$i" }
                    if (id in deletedWoIds) continue
                    val isPriority = id in priorityWorkOrders
                    val incomingMod = maxOf(
                        incoming.optLong("lastModified", 0L),
                        incoming.optLong("createdAt", 0L)
                    )
                    val existing = mergedById[id]
                    val existingMod = existing?.let {
                        maxOf(it.optLong("lastModified", 0L), it.optLong("createdAt", 0L))
                    } ?: 0L
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "work_orders", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.let { existingMod },
                                incomingTs = incomingMod
                            )
                        ) continue
                    }
                    clearDeletion(context, "work_orders", id)
                    val toStore = JSONObject(incoming.toString())
                    if (isPriority) {
                        toStore.put("lastModified", maxOf(incomingMod, System.currentTimeMillis(), existingMod + 1L))
                    }
                    mergedById[id] = toStore
                }

                val mergedArr = JSONArray()
                mergedById.values.forEach { mergedArr.put(it) }
                val mergedStr = mergedArr.toString()
                val existingUpdatedAt = companyPrefs.getLong("desktop_work_orders_updated_at", 0L)
                val changed = mergedStr != (localWorkStr ?: "[]")
                val incomingUpdatedAt = maxOf(
                    existingUpdatedAt,
                    rootJson.optLong("work_orders_updated_at", 0L),
                    if (changed) System.currentTimeMillis() else 0L
                )
                if (changed || localWorkStr == null) {
                    companyPrefs.edit()
                        .putString("desktop_work_orders", mergedStr)
                        .putLong("desktop_work_orders_updated_at", incomingUpdatedAt)
                        .apply { if (markDirtyOnAdopt) putBoolean("desktop_work_orders_cloud_dirty", true) }
                        .commit()
                    restoredCount += 1
                }
            }
        }

        // Route-Wide Technician Notes & Status Updates (ID-based merge with Admin Portal)
        if (rootJson.has("route_notes")) {
            val notesArr = rootJson.optJSONArray("route_notes")
            if (notesArr != null) {
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val localNotesStr = companyPrefs.getString("desktop_route_notes", null)
                val mergedById = LinkedHashMap<String, JSONObject>()
                val deletedNoteIds = incomingDeletedIds["route_notes"].orEmpty()

                if (preserveNewerLocal && !localNotesStr.isNullOrBlank()) {
                    runCatching { JSONArray(localNotesStr) }.getOrNull()?.let { existingArr ->
                        for (i in 0 until existingArr.length()) {
                            val item = existingArr.optJSONObject(i) ?: continue
                            val id = item.optString("id", "").trim()
                            if (id.isNotEmpty() && id !in deletedNoteIds) {
                                mergedById[id] = item
                            }
                        }
                    }
                }

                for (i in 0 until notesArr.length()) {
                    val incoming = notesArr.optJSONObject(i) ?: continue
                    val id = incoming.optString("id", "").trim().ifEmpty { "rnote_${System.currentTimeMillis()}_$i" }
                    if (id in deletedNoteIds) continue
                    val isPriority = id in priorityRouteNotes
                    val incomingMod = maxOf(
                        incoming.optLong("lastModified", 0L),
                        incoming.optLong("createdAtMillis", incoming.optLong("createdAt", 0L))
                    )
                    val existing = mergedById[id]
                    val existingMod = existing?.let {
                        maxOf(it.optLong("lastModified", 0L), it.optLong("createdAtMillis", it.optLong("createdAt", 0L)))
                    } ?: 0L
                    if (preserveNewerLocal && !isPriority) {
                        val delTs = getDeletedTimestamp(context, "route_notes", id)
                        if (SyncTimestampPolicy.isDeletedByTombstone(delTs, incomingMod)) continue
                        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                localTs = existing?.let { existingMod },
                                incomingTs = incomingMod
                            )
                        ) continue
                    }
                    clearDeletion(context, "route_notes", id)
                    val toStore = JSONObject(incoming.toString())
                    if (isPriority) {
                        toStore.put("lastModified", maxOf(incomingMod, System.currentTimeMillis(), existingMod + 1L))
                    }
                    mergedById[id] = toStore
                }

                val mergedArr = JSONArray()
                mergedById.values.forEach { mergedArr.put(it) }
                val mergedStr = mergedArr.toString()
                val existingUpdatedAt = companyPrefs.getLong("desktop_route_notes_updated_at", 0L)
                val changed = mergedStr != (localNotesStr ?: "[]")
                val incomingUpdatedAt = maxOf(
                    existingUpdatedAt,
                    rootJson.optLong("route_notes_updated_at", 0L),
                    if (changed) System.currentTimeMillis() else 0L
                )
                if (changed || localNotesStr == null) {
                    companyPrefs.edit()
                        .putString("desktop_route_notes", mergedStr)
                        .putLong("desktop_route_notes_updated_at", incomingUpdatedAt)
                        .apply { if (markDirtyOnAdopt) putBoolean("desktop_route_notes_cloud_dirty", true) }
                        .commit()
                    restoredCount += 1
                }
            }
        }

        // Direct Funding (Zelle / Cash App handles)
        if (rootJson.has("direct_funding_config")) {
            rootJson.optJSONObject("direct_funding_config")?.let { fundingObj ->
                val tid = fundingObj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                    .ifBlank { TenantConstants.FOUNDING_TENANT_ID }
                val zelle = fundingObj.optString("zelleHandle", "").trim()
                val cashApp = fundingObj.optString("cashAppTag", "").trim()
                if (zelle.isNotEmpty() || cashApp.isNotEmpty()) {
                    val existingFunding = DirectFundingPreferences.load(context, tid)
                    if (!preserveNewerLocal ||
                        (existingFunding.cashAppTag.isBlank() && cashApp.isNotEmpty()) ||
                        (existingFunding.zelleHandle == DirectFundingConfig.DEFAULT_ZELLE_HANDLE && zelle.isNotEmpty())
                    ) {
                        DirectFundingPreferences.save(
                            context = context,
                            tenantId = tid,
                            zelleHandle = zelle.ifBlank { existingFunding.zelleHandle },
                            cashAppTag = cashApp.ifBlank { existingFunding.cashAppTag }
                        )
                        restoredCount += 1
                    }
                }
            }
        }

        // Weekly Route Targets
        if (rootJson.has("weekly_targets")) {
            rootJson.optJSONObject("weekly_targets")?.let { targetsObj ->
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val shouldApplyTargets = !preserveNewerLocal || !companyPrefs.contains("weekly_daily_pool_target")
                if (shouldApplyTargets) {
                    val dailyTarget = targetsObj.optInt("dailyPoolTarget", 4).coerceIn(1, 30)
                    val mode = targetsObj.optString("weeklyTargetMode", "DAILY_GOAL").ifBlank { "DAILY_GOAL" }
                    val includeSat = targetsObj.optBoolean("includeSaturday", false)
                    companyPrefs.edit()
                        .putInt("weekly_daily_pool_target", dailyTarget)
                        .putString("weekly_target_mode", mode)
                        .putBoolean("weekly_include_saturday", includeSat)
                        .commit()
                    restoredCount += 1
                }
            }
        }

        // Enterprise Platform Upgrades Suite
        if (rootJson.has("platform_upgrades")) {
            val rawUpgrades = rootJson.optJSONObject("platform_upgrades")?.toString()
                ?: rootJson.optString("platform_upgrades", "")
            restoredCount += PlatformUpgradesStore.importAllJson(
                context = context,
                rawJson = rawUpgrades,
                overwriteExisting = !preserveNewerLocal
            )
        }

        Log.i(TAG, "Restored $restoredCount total records from JSON backup.")
        return restoredCount > 0
    }

    /**
     * Shares the current CRM backup JSON file via standard Android share sheet.
     */
    fun shareBackupFile(context: Context, backupFile: File) {
        val fileUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            backupFile
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "Rainbow Pools CRM Backup (${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())})"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Save or Export CRM Backup")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /**
     * Reads a backup file selected by the user from Uri and restores records into database.
     */
    suspend fun restoreFromUri(context: Context, database: PoolDatabase, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.contentResolver.openInputStream(uri)?.use { stream ->
                InputStreamReader(stream, Charsets.UTF_8).readText()
            } ?: return@withContext false

            val rootJson = JSONObject(jsonString)
            val success = fileMutex.withLock {
                restoreFromJson(context, database, rootJson)
            }
            if (success) {
                createAutoBackup(context, database)
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from URI: ${e.message}", e)
            false
        }
    }

    /**
     * Backs up CRM data to Firebase Firestore under `/users/{uid}/backups/latest` using:
     * - Chunked Firestore WriteBatch commits (400 ops/batch, well below the 500-op hard limit)
     * - Incremental delta filtering (only uploading records modified since the last successful
     *   cloud backup watermark unless [forceFullSync] is requested or this is the first backup)
     * - Media & document size guards so oversized inline base64 photos never breach Firestore's
     *   1 MiB per-document limit at 100+ active pool accounts.
     */
    suspend fun backupAllToCloud(
        context: Context,
        database: PoolDatabase,
        forceFullSync: Boolean = false
    ): Result<BackupStats> = withContext(Dispatchers.IO) {
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to back up data to Firebase Cloud."))
            val uid = user.uid

            checkpointDatabase(database)

            val databaseId = context.getString(com.example.R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(Firebase.app, databaseId)

            val customers = database.customerDao().getAllCustomersDirect()
            val bodiesOfWater = database.bodyOfWaterDao().getAllBodiesDirect()
            val poolEquipment = database.poolEquipmentDao().getAllEquipmentDirect()
            val reports = database.serviceReportDao().getAllReportsDirect()
            val invoices = database.invoiceDao().getAllInvoicesDirect()
            val chemicals = database.chemicalDao().getAllChemicalsList()
            val technicians = database.technicianDao().getAllTechniciansDirect()
            val routeStops = database.routeStopDao().getAllStopsDirect()
            val stripeConfig = database.stripeConfigDao().getConfigDirect()
            val waterReadings = database.waterChemistryDao().getAllReadingsDirect()

            val lastWatermark = if (forceFullSync) 0L else getCloudBackupWatermark(context, uid)
            val isIncremental = !forceFullSync && lastWatermark > 0L

            val deltaCustomers = DatabaseScalingHelper.selectDeltaRecords(
                records = customers,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaBodies = DatabaseScalingHelper.selectDeltaRecords(
                records = bodiesOfWater,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaPoolEquipment = DatabaseScalingHelper.selectDeltaRecords(
                records = poolEquipment,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaReports = DatabaseScalingHelper.selectDeltaRecords(
                records = reports,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaInvoices = DatabaseScalingHelper.selectDeltaRecords(
                records = invoices,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaChemicals = DatabaseScalingHelper.selectDeltaRecords(
                records = chemicals,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                timestampSelector = { it.lastRestocked }
            )
            val deltaTechnicians = DatabaseScalingHelper.selectDeltaRecords(
                records = technicians,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                timestampSelector = { it.lastModified }
            )
            val deltaRouteStops = DatabaseScalingHelper.selectDeltaRecords(
                records = routeStops,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )
            val deltaWaterReadings = DatabaseScalingHelper.selectDeltaRecords(
                records = waterReadings,
                lastSyncedTimestamp = lastWatermark,
                forceFullSync = forceFullSync,
                isUnsynced = { it.syncStatus != SyncStatus.SYNCED },
                timestampSelector = { it.lastModified }
            )

            val backupDocRef = firestore.collection("users").document(uid)
                .collection("backups").document("latest")

            val batchOps = mutableListOf<DatabaseScalingHelper.FirestoreBatchOp>()

            for (c in deltaCustomers) {
                val map = mapOf<String, Any>(
                    "id" to c.id,
                    "tenantId" to c.tenantId,
                    "name" to c.name,
                    "phone" to c.phone,
                    "email" to c.email,
                    "address" to c.address,
                    "latitude" to c.latitude,
                    "longitude" to c.longitude,
                    "gateCode" to c.gateCode,
                    "petWarning" to c.petWarning,
                    "poolGallons" to c.poolGallons,
                    "poolType" to c.poolType,
                    "surfaceType" to c.surfaceType,
                    "propertyType" to c.propertyType,
                    "commercialFacilityName" to c.commercialFacilityName,
                    "pumpRoomCode" to c.pumpRoomCode,
                    "equipmentNotes" to c.equipmentNotes,
                    "notes" to c.notes,
                    "monthlyRate" to c.monthlyRate,
                    "serviceDayOfWeek" to c.serviceDayOfWeek,
                    "stopOrder" to c.stopOrder,
                    "assignedTechnician" to c.assignedTechnician,
                    "isActive" to c.isActive,
                    "lastModified" to c.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("customers").document(c.id),
                    data = map
                )
            }

            for (b in deltaBodies) {
                val map = mapOf<String, Any>(
                    "id" to b.id,
                    "tenantId" to b.tenantId,
                    "customerId" to b.customerId,
                    "name" to b.name,
                    "waterType" to b.waterType,
                    "gallons" to b.gallons,
                    "surfaceType" to b.surfaceType,
                    "sanitizerType" to b.sanitizerType,
                    "targetPh" to b.targetPh,
                    "targetChlorine" to b.targetChlorine,
                    "minFlowRateGpm" to b.minFlowRateGpm,
                    "maxFilterPressurePsi" to b.maxFilterPressurePsi,
                    "requiresDailyLog" to b.requiresDailyLog,
                    "lastModified" to b.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("bodies_of_water").document(b.id),
                    data = map
                )
            }

            for (eq in deltaPoolEquipment) {
                val map = mutableMapOf<String, Any>(
                    "id" to eq.id,
                    "userId" to uid,
                    "tenantId" to eq.tenantId,
                    "customerId" to eq.customerId,
                    "category" to eq.category,
                    "manufacturer" to eq.manufacturer,
                    "modelNumber" to eq.modelNumber,
                    "serialNumber" to eq.serialNumber,
                    "voltage" to eq.voltage,
                    "horsepowerOrCapacity" to eq.horsepowerOrCapacity,
                    "additionalSpecs" to eq.additionalSpecs,
                    "photoUrisJson" to eq.photoUrisJson.take(200_000),
                    "replacementPartsJson" to eq.replacementPartsJson.take(8000),
                    "maintenanceHistoryJson" to eq.maintenanceHistoryJson.take(16000),
                    "aiScannedDataPlate" to eq.aiScannedDataPlate,
                    "notes" to eq.notes.take(600),
                    "lastModified" to eq.lastModified
                )
                eq.installDateMillis?.takeIf { it >= 0L }?.let { map["installDateMillis"] = it }
                eq.warrantyExpirationMillis?.takeIf { it >= 0L }?.let { map["warrantyExpirationMillis"] = it }
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("pool_equipment").document(eq.id),
                    data = map
                )
            }

            for (r in deltaReports) {
                val safePhotoUri = DatabaseScalingHelper.sanitizePhotoUriForCloud(r.photoUri)
                val map = mapOf<String, Any>(
                    "id" to r.id,
                    "tenantId" to r.tenantId,
                    "customerId" to r.customerId,
                    "customerName" to r.customerName,
                    "address" to r.address,
                    "serviceTimestamp" to r.serviceTimestamp,
                    "technicianName" to r.technicianName,
                    "freeChlorine" to r.freeChlorine,
                    "totalChlorine" to r.totalChlorine,
                    "pH" to r.pH,
                    "totalAlkalinity" to r.totalAlkalinity,
                    "calciumHardness" to r.calciumHardness,
                    "cyanuricAcid" to r.cyanuricAcid,
                    "saltPpm" to r.saltPpm,
                    "waterTempF" to r.waterTempF,
                    "waterClarity" to r.waterClarity,
                    "liquidChlorineOz" to r.liquidChlorineOz,
                    "muriaticAcidOz" to r.muriaticAcidOz,
                    "trichlorTabsCount" to r.trichlorTabsCount,
                    "shockLbs" to r.shockLbs,
                    "bakingSodaLbs" to r.bakingSodaLbs,
                    "saltLbs" to r.saltLbs,
                    "algaecideOz" to r.algaecideOz,
                    "skimmerBasketsEmptied" to r.skimmerBasketsEmptied,
                    "pumpBasketEmptied" to r.pumpBasketEmptied,
                    "surfaceSkimmed" to r.surfaceSkimmed,
                    "wallsBrushed" to r.wallsBrushed,
                    "vacuumedOrRoboticChecked" to r.vacuumedOrRoboticChecked,
                    "filterBackwashed" to r.filterBackwashed,
                    "filterPressurePsi" to r.filterPressurePsi,
                    "flowRateGpm" to r.flowRateGpm,
                    "bodyOfWaterId" to r.bodyOfWaterId,
                    "bodyOfWaterName" to r.bodyOfWaterName,
                    "equipmentInspected" to r.equipmentInspected,
                    "gateLockedOnDeparture" to r.gateLockedOnDeparture,
                    "technicianNotes" to r.technicianNotes,
                    "photoProofLabel" to r.photoProofLabel,
                    "photoUri" to safePhotoUri,
                    "sentToCustomerTimestamp" to (r.sentToCustomerTimestamp ?: 0L),
                    "lastModified" to r.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("reports").document(r.id),
                    data = map
                )
            }

            for (i in deltaInvoices) {
                val map = mapOf<String, Any>(
                    "id" to i.id,
                    "tenantId" to i.tenantId,
                    "invoiceNumber" to i.invoiceNumber,
                    "customerId" to i.customerId,
                    "customerName" to i.customerName,
                    "customerEmail" to i.customerEmail,
                    "amount" to i.amount,
                    "description" to i.description,
                    "issueDate" to i.issueDate,
                    "dueDate" to i.dueDate,
                    "status" to i.status,
                    "stripeCheckoutUrl" to i.stripeCheckoutUrl,
                    "stripePaymentIntentId" to i.stripePaymentIntentId,
                    "paymentMethod" to i.paymentMethod,
                    "paidDate" to (i.paidDate ?: 0L),
                    "lastModified" to i.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("invoices").document(i.id),
                    data = map
                )
            }

            for (ch in deltaChemicals) {
                val map = mapOf<String, Any>(
                    "id" to ch.id,
                    "tenantId" to ch.tenantId,
                    "name" to ch.name,
                    "category" to ch.category,
                    "quantity" to ch.quantity,
                    "unit" to ch.unit,
                    "reorderThreshold" to ch.reorderThreshold,
                    "location" to ch.location,
                    "unitCost" to ch.unitCost,
                    "lastRestocked" to ch.lastRestocked,
                    "lastModified" to ch.lastRestocked
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("chemicals").document(ch.id),
                    data = map
                )
            }

            for (t in deltaTechnicians) {
                val map = mutableMapOf<String, Any>(
                    "id" to t.id,
                    "tenantId" to t.tenantId,
                    "name" to t.name,
                    "pin" to t.pin,
                    "phone" to t.phone,
                    "email" to t.email,
                    "truckNumber" to t.truckNumber,
                    "assignedDays" to t.assignedDays,
                    "isActive" to t.isActive,
                    "isLead" to t.isLead,
                    "homeAddress" to t.homeAddress,
                    "lastModified" to t.lastModified
                )
                if (t.startLat != null && t.startLon != null) {
                    map["startLat"] = t.startLat
                    map["startLon"] = t.startLon
                }
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("technicians").document(t.id),
                    data = map
                )
            }

            for (s in deltaRouteStops) {
                val map = mapOf<String, Any>(
                    "id" to s.id,
                    "tenantId" to s.tenantId,
                    "customerId" to s.customerId,
                    "dayOfWeek" to s.dayOfWeek,
                    "stopOrder" to s.stopOrder,
                    "isCompleted" to s.isCompleted,
                    "completedAt" to (s.completedAt ?: 0L),
                    "notes" to s.notes,
                    "lastModified" to s.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("route_stops").document(s.id),
                    data = map
                )
            }

            if (stripeConfig != null && (forceFullSync || lastWatermark <= 0L || stripeConfig.lastModified > lastWatermark || stripeConfig.syncStatus != SyncStatus.SYNCED)) {
                val map = mapOf<String, Any>(
                    "id" to stripeConfig.id,
                    "tenantId" to stripeConfig.tenantId,
                    "stripeAccountId" to stripeConfig.stripeAccountId,
                    "publishableKey" to stripeConfig.publishableKey,
                    // Never upload Stripe secret keys to cloud Firestore snapshots; keep device-local only
                    "secretKey" to "",
                    "isConnected" to stripeConfig.isConnected,
                    "isLiveMode" to stripeConfig.isLiveMode,
                    "autoInvoicingEnabled" to stripeConfig.autoInvoicingEnabled,
                    "sendReceiptOnPayment" to stripeConfig.sendReceiptOnPayment,
                    "biometricLockEnabled" to stripeConfig.biometricLockEnabled,
                    "masterPin" to stripeConfig.masterPin,
                    "companyName" to stripeConfig.companyName,
                    "companyEmail" to stripeConfig.companyEmail,
                    "companyPhone" to stripeConfig.companyPhone,
                    "lastModified" to stripeConfig.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("stripe_config").document("1"),
                    data = map
                )
            }

            for (w in deltaWaterReadings) {
                val map = mapOf<String, Any>(
                    "id" to w.id,
                    "tenantId" to w.tenantId,
                    "userId" to uid,
                    "customerId" to w.customerId,
                    "customerName" to w.customerName,
                    "poolGallons" to w.poolGallons,
                    "poolType" to w.poolType,
                    "ph" to w.ph,
                    "freeChlorine" to w.freeChlorine,
                    "totalAlkalinity" to w.totalAlkalinity,
                    "technicianName" to w.technicianName,
                    "notes" to w.notes,
                    "statusSummary" to w.statusSummary,
                    "createdAtMillis" to w.createdAtMillis,
                    "updatedAtMillis" to w.updatedAtMillis,
                    "lastModified" to w.lastModified
                )
                batchOps += DatabaseScalingHelper.FirestoreBatchOp.Set(
                    ref = backupDocRef.collection("water_chemistry_readings").document(w.id),
                    data = map
                )
            }

            // Prune deleted records from backups/latest subcollections in the same chunked batches
            val tombstonePrefs = context.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            for ((k, v) in tombstonePrefs.all) {
                if (!k.startsWith("del_") || v !is Long || v <= 0L) continue
                if (isIncremental && v <= lastWatermark) continue
                val rest = k.removePrefix("del_")
                val backupCol = when {
                    rest.startsWith("customers_") -> "customers" to rest.removePrefix("customers_")
                    rest.startsWith("bodies_of_water_") -> "bodies_of_water" to rest.removePrefix("bodies_of_water_")
                    rest.startsWith("pool_equipment_") -> "pool_equipment" to rest.removePrefix("pool_equipment_")
                    rest.startsWith("service_reports_") -> "reports" to rest.removePrefix("service_reports_")
                    rest.startsWith("invoices_") -> "invoices" to rest.removePrefix("invoices_")
                    rest.startsWith("chemicals_") -> "chemicals" to rest.removePrefix("chemicals_")
                    rest.startsWith("technicians_") -> "technicians" to rest.removePrefix("technicians_")
                    rest.startsWith("route_stops_") -> "route_stops" to rest.removePrefix("route_stops_")
                    rest.startsWith("water_chemistry_readings_") -> "water_chemistry_readings" to rest.removePrefix("water_chemistry_readings_")
                    else -> null
                } ?: continue
                if (backupCol.second.isNotBlank()) {
                    batchOps += DatabaseScalingHelper.FirestoreBatchOp.Delete(
                        ref = backupDocRef.collection(backupCol.first).document(backupCol.second)
                    )
                }
            }

            val committedOps = DatabaseScalingHelper.commitFirestoreBatches(
                firestore = firestore,
                operations = batchOps,
                batchSize = DatabaseScalingHelper.FIRESTORE_BATCH_LIMIT
            )

            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            val rawWorkOrdersJson = companyPrefs.getString("desktop_work_orders", null)?.takeIf { it.isNotBlank() } ?: "[]"
            val workOrdersJson = DatabaseScalingHelper.sanitizeWorkOrdersJsonForCloud(rawWorkOrdersJson)
            val workOrdersCount = runCatching { JSONArray(workOrdersJson).length() }.getOrDefault(0)
            val routeNotesJson = companyPrefs.getString("desktop_route_notes", null)?.takeIf { it.isNotBlank() } ?: "[]"
            val routeNotesCount = runCatching { JSONArray(routeNotesJson).length() }.getOrDefault(0)
            val directFunding = DirectFundingPreferences.load(context, TenantConstants.FOUNDING_TENANT_ID)
            val directFundingJson = JSONObject().apply {
                put("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                put("zelleHandle", directFunding.zelleHandle)
                put("cashAppTag", directFunding.cashAppTag)
                put("defaultPaymentMethod", directFunding.defaultPaymentMethod)
            }.toString()
            val weeklyTargetsJson = JSONObject().apply {
                put("dailyPoolTarget", companyPrefs.getInt("weekly_daily_pool_target", 4))
                put("weeklyTargetMode", companyPrefs.getString("weekly_target_mode", "DAILY_GOAL") ?: "DAILY_GOAL")
                put("includeSaturday", companyPrefs.getBoolean("weekly_include_saturday", false))
            }.toString()
            val nowTs = System.currentTimeMillis()

            // Keep users/{uid}/backups/desktop_state in sync with backups/latest so web & Android share one truth
            runCatching {
                firestore.collection("users").document(uid)
                    .collection("backups").document("desktop_state")
                    .set(
                        mapOf(
                            "workOrdersJson" to workOrdersJson,
                            "deletedWorkOrderIds" to getRecentDeletedIds(context, "work_orders", 200),
                            "routeNotesJson" to routeNotesJson,
                            "updatedAtMillis" to nowTs,
                            "userId" to uid
                        ),
                        com.google.firebase.firestore.SetOptions.merge()
                    ).await()
            }

            val companyParamsJson = companyPrefs.getString("chemical_parameters", null)
            if (!companyParamsJson.isNullOrBlank()) {
                val parsedParams = com.example.data.model.CompanyChemicalParameters.fromJson(companyParamsJson)
                runCatching {
                    firestore.collection("users")
                        .document(uid)
                        .collection("settings")
                        .document("chemical_parameters")
                        .set(parsedParams.toMap())
                        .await()
                    companyPrefs.edit().putBoolean("company_parameters_cloud_dirty", false).commit()
                }
            }

            val platformUpgradesJson = PlatformUpgradesStore.exportAllJson(context)

            val meta = mapOf(
                "lastBackupTimestamp" to nowTs,
                "customerCount" to customers.size,
                "bodyOfWaterCount" to bodiesOfWater.size,
                "poolEquipmentCount" to poolEquipment.size,
                "reportCount" to reports.size,
                "invoiceCount" to invoices.size,
                "chemicalCount" to chemicals.size,
                "technicianCount" to technicians.size,
                "routeStopCount" to routeStops.size,
                "waterChemistryCount" to waterReadings.size,
                "workOrdersCount" to workOrdersCount,
                "workOrdersJson" to workOrdersJson,
                "routeNotesCount" to routeNotesCount,
                "routeNotesJson" to routeNotesJson,
                "companyParametersJson" to (companyParamsJson ?: ""),
                "directFundingJson" to directFundingJson,
                "weeklyTargetsJson" to weeklyTargetsJson,
                "platformUpgradesJson" to platformUpgradesJson,
                "backupBy" to (user.email ?: "Field Technician"),
                "syncMode" to if (isIncremental) "DELTA_BATCH" else "FULL_BATCH",
                "uploadedDeltaCount" to committedOps,
                "status" to "COMPLETED"
            )
            backupDocRef.set(meta).await()
            saveCloudBackupWatermark(context, uid, nowTs)

            createAutoBackup(context, database)

            Result.success(
                BackupStats(
                    customerCount = customers.size,
                    reportCount = reports.size,
                    invoiceCount = invoices.size,
                    chemicalCount = chemicals.size,
                    technicianCount = technicians.size,
                    timestamp = System.currentTimeMillis(),
                    routeStopCount = routeStops.size,
                    waterChemistryCount = waterReadings.size,
                    bodyOfWaterCount = bodiesOfWater.size,
                    uploadedDeltaCount = committedOps,
                    isIncrementalDelta = isIncremental
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cloud backup error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Restores all CRM collections from BOTH the live real-time operational collections
     * (`/users/{uid}/{col}`) AND the backup snapshot (`/users/{uid}/backups/latest/{col}`),
     * reconciling every record by newest timestamp so live edits (e.g. truck chlorine deductions)
     * ALWAYS take precedence over any older manual snapshot.
     */
    suspend fun restoreAllFromCloud(context: Context, database: PoolDatabase): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to restore data from Firebase Cloud."))
            val uid = user.uid

            val databaseId = context.getString(com.example.R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(Firebase.app, databaseId)

            val userRef = firestore.collection("users").document(uid)
            val backupDocRef = userRef.collection("backups").document("latest")

            // Merges documents from the live operational collection and the backup snapshot by newest timestamp
            suspend fun fetchMergedDocs(
                liveCollection: String,
                backupCollection: String,
                tsExtractor: (com.google.firebase.firestore.DocumentSnapshot) -> Long
            ): List<com.google.firebase.firestore.DocumentSnapshot> {
                val merged = LinkedHashMap<String, Pair<Long, com.google.firebase.firestore.DocumentSnapshot>>()
                val backupDocs = runCatching { backupDocRef.collection(backupCollection).get().await().documents }.getOrDefault(emptyList())
                for (doc in backupDocs) {
                    val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    merged[id] = tsExtractor(doc) to doc
                }
                val liveDocs = runCatching { userRef.collection(liveCollection).get().await().documents }.getOrDefault(emptyList())
                for (doc in liveDocs) {
                    val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    val liveTs = tsExtractor(doc)
                    val existing = merged[id]
                    if (existing == null || liveTs >= existing.first) {
                        merged[id] = liveTs to doc
                    }
                }
                return merged.values.map { it.second }
            }

            var restoredTotal = 0

            val custDocs = fetchMergedDocs("customers", "customers") { it.getLong("lastModified") ?: 0L }
            val custList = mutableListOf<Customer>()
            for (doc in custDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "customers", id), remoteMod)) continue
                val existing = database.customerDao().getCustomerById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                custList.add(
                    Customer(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        name = doc.getString("name") ?: "",
                        phone = doc.getString("phone") ?: "",
                        email = doc.getString("email") ?: "",
                        address = doc.getString("address") ?: "",
                        latitude = doc.getDouble("latitude") ?: 27.9506,
                        longitude = doc.getDouble("longitude") ?: -82.4572,
                        gateCode = doc.getString("gateCode") ?: "",
                        petWarning = doc.getString("petWarning") ?: "",
                        poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                        poolType = doc.getString("poolType") ?: "Chlorine",
                        surfaceType = doc.getString("surfaceType") ?: "Plaster",
                        propertyType = doc.getString("propertyType")?.takeIf { it.isNotBlank() } ?: PropertyType.RESIDENTIAL.name,
                        commercialFacilityName = doc.getString("commercialFacilityName") ?: "",
                        pumpRoomCode = doc.getString("pumpRoomCode") ?: "",
                        equipmentNotes = doc.getString("equipmentNotes") ?: "",
                        notes = doc.getString("notes") ?: "",
                        monthlyRate = doc.getDouble("monthlyRate") ?: 165.0,
                        serviceDayOfWeek = doc.getString("serviceDayOfWeek") ?: "Monday",
                        stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                        assignedTechnician = doc.getString("assignedTechnician") ?: "Robert Offenbacker",
                        isActive = doc.getBoolean("isActive") ?: true,
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (custList.isNotEmpty()) {
                database.customerDao().insertCustomers(custList)
                restoredTotal += custList.size
            }

            // Bodies of Water (restored after customers to satisfy customerId FK)
            val bodyDocs = fetchMergedDocs("bodies_of_water", "bodies_of_water") { it.getLong("lastModified") ?: 0L }
            val bodyList = mutableListOf<BodyOfWater>()
            for (doc in bodyDocs) {
                val id = doc.getString("id") ?: doc.id
                val custId = (doc.getString("customerId") ?: "").trim()
                if (custId.isEmpty() || database.customerDao().getCustomerById(custId) == null) continue
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "bodies_of_water", id), remoteMod)) continue
                val existing = database.bodyOfWaterDao().getBodyById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                bodyList.add(
                    BodyOfWater(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        customerId = custId,
                        name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: "Main Pool",
                        waterType = doc.getString("waterType")?.takeIf { it.isNotBlank() } ?: "POOL",
                        gallons = doc.getLong("gallons")?.toInt()?.coerceAtLeast(100) ?: 15000,
                        surfaceType = doc.getString("surfaceType") ?: "Plaster",
                        sanitizerType = doc.getString("sanitizerType") ?: "Chlorine",
                        targetPh = doc.getDouble("targetPh") ?: 7.4,
                        targetChlorine = doc.getDouble("targetChlorine") ?: 3.0,
                        minFlowRateGpm = doc.getDouble("minFlowRateGpm") ?: 0.0,
                        maxFilterPressurePsi = doc.getDouble("maxFilterPressurePsi") ?: 30.0,
                        requiresDailyLog = doc.getBoolean("requiresDailyLog") ?: false,
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (bodyList.isNotEmpty()) {
                database.bodyOfWaterDao().insertBodies(bodyList)
                restoredTotal += bodyList.size
            }

            // Pool Equipment (restored after customers to satisfy customerId FK)
            val equipDocs = fetchMergedDocs("pool_equipment", "pool_equipment") { it.getLong("lastModified") ?: 0L }
            val equipList = mutableListOf<PoolEquipment>()
            for (doc in equipDocs) {
                val id = doc.getString("id") ?: doc.id
                val custId = (doc.getString("customerId") ?: "").trim()
                if (custId.isEmpty() || database.customerDao().getCustomerById(custId) == null) continue
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "pool_equipment", id), remoteMod)) continue
                val existing = database.poolEquipmentDao().getEquipmentById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                equipList.add(
                    PoolEquipment(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        customerId = custId,
                        category = doc.getString("category")?.takeIf { it.isNotBlank() } ?: "Pump",
                        manufacturer = doc.getString("manufacturer") ?: "",
                        modelNumber = doc.getString("modelNumber") ?: "",
                        serialNumber = doc.getString("serialNumber") ?: "",
                        voltage = doc.getString("voltage") ?: "",
                        horsepowerOrCapacity = doc.getString("horsepowerOrCapacity") ?: "",
                        additionalSpecs = doc.getString("additionalSpecs") ?: "",
                        installDateMillis = doc.getLong("installDateMillis"),
                        warrantyExpirationMillis = doc.getLong("warrantyExpirationMillis"),
                        photoUrisJson = doc.getString("photoUrisJson") ?: "[]",
                        replacementPartsJson = doc.getString("replacementPartsJson") ?: "[]",
                        maintenanceHistoryJson = doc.getString("maintenanceHistoryJson") ?: "[]",
                        aiScannedDataPlate = doc.getBoolean("aiScannedDataPlate") ?: false,
                        notes = doc.getString("notes") ?: "",
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (equipList.isNotEmpty()) {
                database.poolEquipmentDao().insertEquipmentList(equipList)
                restoredTotal += equipList.size
            }

            val repDocs = fetchMergedDocs("service_reports", "reports") { it.getLong("lastModified") ?: 0L }
            val repList = mutableListOf<ServiceReport>()
            for (doc in repDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "service_reports", id), remoteMod)) continue
                val existing = database.serviceReportDao().getReportById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                repList.add(
                    ServiceReport(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        customerId = doc.getString("customerId") ?: "",
                        customerName = doc.getString("customerName") ?: "",
                        address = doc.getString("address") ?: "",
                        serviceTimestamp = doc.getLong("serviceTimestamp") ?: System.currentTimeMillis(),
                        technicianName = doc.getString("technicianName") ?: "Lead Technician",
                        freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                        totalChlorine = doc.getDouble("totalChlorine") ?: 3.0,
                        pH = doc.getDouble("pH") ?: 7.4,
                        totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                        calciumHardness = doc.getLong("calciumHardness")?.toInt() ?: 250,
                        cyanuricAcid = doc.getLong("cyanuricAcid")?.toInt() ?: 40,
                        saltPpm = doc.getLong("saltPpm")?.toInt() ?: 3000,
                        waterTempF = doc.getLong("waterTempF")?.toInt() ?: 78,
                        waterClarity = doc.getString("waterClarity") ?: "Crystal Clear",
                        liquidChlorineOz = doc.getDouble("liquidChlorineOz") ?: 0.0,
                        muriaticAcidOz = doc.getDouble("muriaticAcidOz") ?: 0.0,
                        trichlorTabsCount = doc.getLong("trichlorTabsCount")?.toInt() ?: 0,
                        shockLbs = doc.getDouble("shockLbs") ?: 0.0,
                        bakingSodaLbs = doc.getDouble("bakingSodaLbs") ?: 0.0,
                        saltLbs = doc.getDouble("saltLbs") ?: 0.0,
                        algaecideOz = doc.getDouble("algaecideOz") ?: 0.0,
                        skimmerBasketsEmptied = doc.getBoolean("skimmerBasketsEmptied") ?: true,
                        pumpBasketEmptied = doc.getBoolean("pumpBasketEmptied") ?: true,
                        surfaceSkimmed = doc.getBoolean("surfaceSkimmed") ?: true,
                        wallsBrushed = doc.getBoolean("wallsBrushed") ?: true,
                        vacuumedOrRoboticChecked = doc.getBoolean("vacuumedOrRoboticChecked") ?: true,
                        filterBackwashed = doc.getBoolean("filterBackwashed") ?: false,
                        filterPressurePsi = doc.getLong("filterPressurePsi")?.toInt() ?: 14,
                        flowRateGpm = doc.getDouble("flowRateGpm") ?: 0.0,
                        bodyOfWaterId = doc.getString("bodyOfWaterId") ?: "",
                        bodyOfWaterName = doc.getString("bodyOfWaterName") ?: "",
                        equipmentInspected = doc.getBoolean("equipmentInspected") ?: true,
                        gateLockedOnDeparture = doc.getBoolean("gateLockedOnDeparture") ?: true,
                        technicianNotes = doc.getString("technicianNotes") ?: "",
                        photoProofLabel = doc.getString("photoProofLabel") ?: "Water clear & gate secured",
                        photoUri = run {
                            val rawUri = doc.getString("photoUri").orEmpty().trim()
                            val rawDataUrl = doc.getString("photoDataUrl").orEmpty().trim()
                            val isLocalPresent = when {
                                rawUri.startsWith("file://", ignoreCase = true) -> {
                                    val p = android.net.Uri.parse(rawUri).path
                                    !p.isNullOrBlank() && java.io.File(p).isFile
                                }
                                rawUri.startsWith("/") -> java.io.File(rawUri).isFile
                                rawUri.startsWith("https://", ignoreCase = true) -> true
                                rawUri.startsWith("content://", ignoreCase = true) -> existing?.photoUri == rawUri
                                else -> false
                            }
                            when {
                                rawUri.startsWith("data:image/", ignoreCase = true) ->
                                    DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, rawUri, "rep_$id")
                                isLocalPresent -> rawUri
                                rawDataUrl.startsWith("data:image/", ignoreCase = true) ->
                                    DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, rawDataUrl, "rep_$id")
                                !existing?.photoUri.isNullOrBlank() -> existing!!.photoUri
                                else -> rawUri
                            }
                        },
                        sentToCustomerTimestamp = doc.getLong("sentToCustomerTimestamp")?.takeIf { it > 0 },
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (repList.isNotEmpty()) {
                database.serviceReportDao().insertReports(repList)
                restoredTotal += repList.size
            }

            val invDocs = fetchMergedDocs("invoices", "invoices") { it.getLong("lastModified") ?: 0L }
            val invList = mutableListOf<Invoice>()
            for (doc in invDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = doc.getLong("lastModified") ?: 0L
                val remoteStatus = doc.getString("status") ?: "PENDING"
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "invoices", id), remoteMod)) continue
                val existing = database.invoiceDao().getInvoiceById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                if (existing != null &&
                    !SyncTimestampPolicy.isSeededOrDefault(existing.lastModified) &&
                    existing.status.equals("PAID", ignoreCase = true) &&
                    !remoteStatus.equals("PAID", ignoreCase = true) &&
                    existing.lastModified >= remoteMod
                ) continue
                invList.add(
                    Invoice(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        invoiceNumber = doc.getString("invoiceNumber") ?: "INV-${doc.id.takeLast(4)}",
                        customerId = doc.getString("customerId") ?: "",
                        customerName = doc.getString("customerName") ?: "",
                        customerEmail = doc.getString("customerEmail") ?: "",
                        amount = doc.getDouble("amount") ?: 160.0,
                        issueDate = doc.getLong("issueDate") ?: System.currentTimeMillis(),
                        dueDate = doc.getLong("dueDate") ?: System.currentTimeMillis(),
                        status = remoteStatus,
                        description = doc.getString("description") ?: "Regular Pool Service",
                        stripeCheckoutUrl = doc.getString("stripeCheckoutUrl") ?: "",
                        stripePaymentIntentId = doc.getString("stripePaymentIntentId") ?: "",
                        paymentMethod = doc.getString("paymentMethod") ?: "",
                        paidDate = doc.getLong("paidDate")?.takeIf { it > 0 },
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (invList.isNotEmpty()) {
                database.invoiceDao().insertInvoices(invList)
                restoredTotal += invList.size
            }

            val chemDocs = fetchMergedDocs("chemicals", "chemicals") {
                maxOf(it.getLong("lastRestocked") ?: 0L, it.getLong("lastModified") ?: 0L)
            }
            val chemList = mutableListOf<ChemicalEntity>()
            for (doc in chemDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = maxOf(doc.getLong("lastRestocked") ?: 0L, doc.getLong("lastModified") ?: 0L)
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "chemicals", id), remoteMod)) continue
                val existing = database.chemicalDao().getChemicalById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastRestocked,
                        incomingTs = remoteMod,
                        localUnsynced = isEntityCloudDirty(context, "chemicals", id)
                    )
                ) continue
                clearEntityCloudDirty(context, "chemicals", id)
                chemList.add(
                    ChemicalEntity(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        name = doc.getString("name") ?: "Chemical",
                        category = doc.getString("category") ?: "General",
                        quantity = doc.getDouble("quantity") ?: 0.0,
                        unit = doc.getString("unit") ?: "Gallons",
                        reorderThreshold = doc.getDouble("reorderThreshold") ?: 2.0,
                        location = doc.getString("location") ?: "Truck #1",
                        unitCost = (doc.getDouble("unitCost") ?: existing?.unitCost ?: 0.0).coerceAtLeast(0.0),
                        lastRestocked = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastRestocked)
                    )
                )
            }
            if (chemList.isNotEmpty()) {
                database.chemicalDao().insertChemicals(chemList)
                restoredTotal += chemList.size
            }

            val techDocs = fetchMergedDocs("technicians", "technicians") { it.getLong("lastModified") ?: 0L }
            val techList = mutableListOf<Technician>()
            for (doc in techDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "technicians", id), remoteMod)) continue
                val existing = database.technicianDao().getTechnicianById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = isEntityCloudDirty(context, "technicians", id)
                    )
                ) continue
                clearEntityCloudDirty(context, "technicians", id)
                val lat = doc.getDouble("startLat")?.takeIf { it.isFinite() }
                val lon = doc.getDouble("startLon")?.takeIf { it.isFinite() }
                techList.add(
                    Technician(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        name = doc.getString("name") ?: "Technician",
                        pin = doc.getString("pin") ?: "1234",
                        phone = doc.getString("phone") ?: "",
                        email = doc.getString("email") ?: "",
                        truckNumber = doc.getString("truckNumber") ?: "Truck #1",
                        assignedDays = doc.getString("assignedDays") ?: "Monday",
                        isActive = doc.getBoolean("isActive") ?: true,
                        isLead = doc.getBoolean("isLead") ?: false,
                        homeAddress = doc.getString("homeAddress") ?: "",
                        startLat = if (lat != null && lon != null) lat else null,
                        startLon = if (lat != null && lon != null) lon else null,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (techList.isNotEmpty()) {
                database.technicianDao().insertTechnicians(techList)
                restoredTotal += techList.size
            }

            val stopDocs = fetchMergedDocs("route_stops", "route_stops") { it.getLong("lastModified") ?: 0L }
            val stopList = mutableListOf<RouteStop>()
            for (doc in stopDocs) {
                val id = doc.getString("id") ?: doc.id
                val remoteMod = doc.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "route_stops", id), remoteMod)) continue
                val existing = database.routeStopDao().getStopById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                stopList.add(
                    RouteStop(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        customerId = doc.getString("customerId") ?: "",
                        dayOfWeek = doc.getString("dayOfWeek") ?: "Monday",
                        stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                        isCompleted = doc.getBoolean("isCompleted") ?: false,
                        completedAt = doc.getLong("completedAt")?.takeIf { it > 0 },
                        notes = doc.getString("notes") ?: "",
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                    )
                )
            }
            if (stopList.isNotEmpty()) {
                database.routeStopDao().insertStops(stopList)
                restoredTotal += stopList.size
            }

            val liveStripeSnap = runCatching { userRef.collection("stripe_config").document("1").get().await() }.getOrNull()
            val backupStripeSnap = runCatching { backupDocRef.collection("stripe_config").document("1").get().await() }.getOrNull()
            val stripeSnap = listOfNotNull(
                liveStripeSnap?.takeIf { it.exists() },
                backupStripeSnap?.takeIf { it.exists() }
            ).maxByOrNull { it.getLong("lastModified") ?: 0L }
            if (stripeSnap != null && stripeSnap.exists()) {
                val existingLocalStripe = database.stripeConfigDao().getConfigDirect()
                val remoteMod = stripeSnap.getLong("lastModified") ?: 0L
                if (SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existingLocalStripe?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existingLocalStripe != null && existingLocalStripe.syncStatus != SyncStatus.SYNCED
                    )
                ) {
                    val restoredSecretKey = stripeSnap.getString("secretKey")
                        ?.takeIf { it.isNotBlank() }
                        ?: existingLocalStripe?.secretKey.orEmpty()
                    database.stripeConfigDao().insertConfig(
                        StripeConfig(
                            id = 1,
                            tenantId = stripeSnap.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                            stripeAccountId = stripeSnap.getString("stripeAccountId") ?: "acct_1N9PoolPro789",
                            publishableKey = stripeSnap.getString("publishableKey") ?: "",
                            secretKey = restoredSecretKey,
                            isConnected = stripeSnap.getBoolean("isConnected") ?: true,
                            isLiveMode = stripeSnap.getBoolean("isLiveMode") ?: false,
                            autoInvoicingEnabled = stripeSnap.getBoolean("autoInvoicingEnabled") ?: true,
                            sendReceiptOnPayment = stripeSnap.getBoolean("sendReceiptOnPayment") ?: true,
                            biometricLockEnabled = stripeSnap.getBoolean("biometricLockEnabled") ?: false,
                            masterPin = stripeSnap.getString("masterPin") ?: "1234",
                            companyName = stripeSnap.getString("companyName") ?: "Rainbow Pools",
                            companyEmail = stripeSnap.getString("companyEmail") ?: "service@rainbowpools.com",
                            companyPhone = stripeSnap.getString("companyPhone") ?: "(555) 438-7665",
                            syncStatus = SyncStatus.SYNCED,
                            lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existingLocalStripe?.lastModified)
                        )
                    )
                    restoredTotal += 1
                }
            }

            val waterDocs = fetchMergedDocs("water_chemistry_readings", "water_chemistry_readings") {
                maxOf(
                    it.getLong("lastModified") ?: 0L,
                    it.getLong("updatedAtMillis") ?: 0L,
                    it.getLong("createdAtMillis") ?: 0L
                )
            }
            val waterList = mutableListOf<WaterChemistryReadingEntity>()
            for (doc in waterDocs) {
                val id = doc.getString("id") ?: doc.id
                val created = doc.getLong("createdAtMillis") ?: 0L
                val remoteMod = maxOf(
                    doc.getLong("lastModified") ?: 0L,
                    doc.getLong("updatedAtMillis") ?: 0L,
                    created
                )
                if (SyncTimestampPolicy.isDeletedByTombstone(getDeletedTimestamp(context, "water_chemistry_readings", id), remoteMod)) continue
                val existing = database.waterChemistryDao().getReadingById(id)
                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = existing?.lastModified,
                        incomingTs = remoteMod,
                        localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED
                    )
                ) continue
                val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                val effectiveCreated = created.takeIf { it > 0L } ?: existing?.createdAtMillis ?: effectiveMod
                waterList.add(
                    WaterChemistryReadingEntity(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: TenantConstants.FOUNDING_TENANT_ID,
                        userId = doc.getString("userId") ?: uid,
                        customerId = doc.getString("customerId") ?: "",
                        customerName = doc.getString("customerName") ?: "",
                        poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                        poolType = doc.getString("poolType") ?: "Chlorine",
                        ph = doc.getDouble("ph") ?: 7.4,
                        freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                        totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                        technicianName = doc.getString("technicianName") ?: "",
                        notes = doc.getString("notes") ?: "",
                        statusSummary = doc.getString("statusSummary") ?: "Balanced",
                        createdAtMillis = effectiveCreated,
                        updatedAtMillis = maxOf(doc.getLong("updatedAtMillis") ?: 0L, effectiveCreated, effectiveMod),
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = effectiveMod
                    )
                )
            }
            if (waterList.isNotEmpty()) {
                database.waterChemistryDao().insertReadings(waterList)
                restoredTotal += waterList.size
            }

            // Restore Work Orders from both desktop_state and backups/latest (ID-merged, tombstone-aware)
            val desktopStateSnap = runCatching {
                firestore.collection("users").document(uid)
                    .collection("backups").document("desktop_state")
                    .get().await()
            }.getOrNull()
            val latestMetaSnap = runCatching { backupDocRef.get().await() }.getOrNull()
            val cloudWorkOrdersCandidates = listOfNotNull(
                desktopStateSnap?.takeIf { it.exists() }?.getString("workOrdersJson"),
                latestMetaSnap?.takeIf { it.exists() }?.getString("workOrdersJson")
            ).filter { it.isNotBlank() }

            if (cloudWorkOrdersCandidates.isNotEmpty()) {
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val mergedById = LinkedHashMap<String, com.example.data.model.WorkOrder>()
                val existingLocal = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(
                    companyPrefs.getString("desktop_work_orders", null)
                )
                for (wo in existingLocal) {
                    val mod = maxOf(wo.lastModified, wo.createdAt)
                    val delTs = getDeletedTimestamp(context, "work_orders", wo.id)
                    if (delTs > 0L && delTs >= mod) continue
                    mergedById[wo.id] = wo
                }
                for (rawJson in cloudWorkOrdersCandidates) {
                    for (wo in com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(rawJson)) {
                        val mod = maxOf(wo.lastModified, wo.createdAt)
                        val delTs = getDeletedTimestamp(context, "work_orders", wo.id)
                        if (delTs > 0L && (mod <= 0L || delTs >= mod)) continue
                        val cur = mergedById[wo.id]
                        val curMod = cur?.let { maxOf(it.lastModified, it.createdAt) } ?: 0L
                        if (cur == null || mod > curMod) {
                            mergedById[wo.id] = wo
                        }
                    }
                }
                val mergedList = mergedById.values.sortedByDescending { it.createdAt }
                if (mergedList.isNotEmpty()) {
                    companyPrefs.edit()
                        .putString("desktop_work_orders", com.example.data.model.WorkOrderJsonCodec.toJsonArrayString(mergedList))
                        .putLong("desktop_work_orders_updated_at", System.currentTimeMillis())
                        .commit()
                    restoredTotal += mergedList.size
                }
            }

            val cloudRouteNotesCandidates = listOfNotNull(
                desktopStateSnap?.takeIf { it.exists() }?.getString("routeNotesJson"),
                latestMetaSnap?.takeIf { it.exists() }?.getString("routeNotesJson")
            ).filter { it.isNotBlank() }

            if (cloudRouteNotesCandidates.isNotEmpty()) {
                val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                val mergedNotesById = LinkedHashMap<String, com.example.data.model.RouteStatusNote>()
                val existingLocalNotes = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                    companyPrefs.getString("desktop_route_notes", null)
                )
                for (note in existingLocalNotes) {
                    val mod = maxOf(note.lastModified, note.createdAtMillis)
                    val delTs = getDeletedTimestamp(context, "route_notes", note.id)
                    if (delTs > 0L && delTs >= mod) continue
                    mergedNotesById[note.id] = note
                }
                for (rawJson in cloudRouteNotesCandidates) {
                    for (note in com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(rawJson)) {
                        val mod = maxOf(note.lastModified, note.createdAtMillis)
                        val delTs = getDeletedTimestamp(context, "route_notes", note.id)
                        if (delTs > 0L && (mod <= 0L || delTs >= mod)) continue
                        val cur = mergedNotesById[note.id]
                        val curMod = cur?.let { maxOf(it.lastModified, it.createdAtMillis) } ?: 0L
                        if (cur == null || mod > curMod) {
                            mergedNotesById[note.id] = note
                        }
                    }
                }
                val mergedNotesList = mergedNotesById.values.sortedByDescending { it.createdAtMillis }
                if (mergedNotesList.isNotEmpty()) {
                    companyPrefs.edit()
                        .putString("desktop_route_notes", com.example.data.model.RouteStatusNoteJsonCodec.toJsonArrayString(mergedNotesList))
                        .putLong("desktop_route_notes_updated_at", System.currentTimeMillis())
                        .commit()
                    restoredTotal += mergedNotesList.size
                }
            }

            // Restore Company Chemical Parameters (respecting newer timestamps)
            val companyPrefsForParams = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            val localParamsRaw = companyPrefsForParams.getString("chemical_parameters", null)
            val localParams = com.example.data.model.CompanyChemicalParameters.fromJson(localParamsRaw)
            val backupParamsRaw = latestMetaSnap?.takeIf { it.exists() }?.getString("companyParametersJson")
            val liveCloudParams = runCatching {
                val snap = firestore.collection("users")
                    .document(uid)
                    .collection("settings")
                    .document("chemical_parameters")
                    .get()
                    .await()
                if (snap.exists()) snap.data?.let { com.example.data.model.CompanyChemicalParameters.fromMap(it) } else null
            }.getOrNull()
            val backupParams = backupParamsRaw?.takeIf { it.isNotBlank() }?.let {
                com.example.data.model.CompanyChemicalParameters.fromJson(it)
            }
            val bestCloudParams = listOfNotNull(liveCloudParams, backupParams)
                .maxByOrNull { it.lastUpdatedTimestamp }
            if (bestCloudParams != null &&
                (localParamsRaw.isNullOrBlank() || bestCloudParams.lastUpdatedTimestamp > localParams.lastUpdatedTimestamp)
            ) {
                companyPrefsForParams.edit()
                    .putString("chemical_parameters", bestCloudParams.toJson())
                    .putBoolean("company_parameters_cloud_dirty", false)
                    .commit()
                restoredTotal += 1
            }

            // Restore Direct Funding (Zelle & Cash App)
            latestMetaSnap?.takeIf { it.exists() }?.getString("directFundingJson")
                ?.takeIf { it.isNotBlank() }
                ?.let { raw ->
                    runCatching { JSONObject(raw) }.getOrNull()?.let { obj ->
                        val tid = obj.optString("tenantId", TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { TenantConstants.FOUNDING_TENANT_ID }
                        val zelle = obj.optString("zelleHandle", "").trim()
                        val cashApp = obj.optString("cashAppTag", "").trim()
                        if (zelle.isNotEmpty() || cashApp.isNotEmpty()) {
                            DirectFundingPreferences.save(context, tid, zelle, cashApp)
                            restoredTotal += 1
                        }
                    }
                }

            // Restore Weekly Route Targets
            latestMetaSnap?.takeIf { it.exists() }?.getString("weeklyTargetsJson")
                ?.takeIf { it.isNotBlank() }
                ?.let { raw ->
                    runCatching { JSONObject(raw) }.getOrNull()?.let { obj ->
                        companyPrefsForParams.edit()
                            .putInt("weekly_daily_pool_target", obj.optInt("dailyPoolTarget", 4).coerceIn(1, 30))
                            .putString("weekly_target_mode", obj.optString("weeklyTargetMode", "DAILY_GOAL").ifBlank { "DAILY_GOAL" })
                            .putBoolean("weekly_include_saturday", obj.optBoolean("includeSaturday", false))
                            .commit()
                        restoredTotal += 1
                    }
                }

            // Restore Enterprise Platform Upgrades Suite
            latestMetaSnap?.takeIf { it.exists() }?.getString("platformUpgradesJson")
                ?.takeIf { it.isNotBlank() && it != "{}" }
                ?.let { raw ->
                    restoredTotal += PlatformUpgradesStore.importAllJson(
                        context = context,
                        rawJson = raw,
                        overwriteExisting = false
                    )
                }

            if (restoredTotal > 0) {
                createAutoBackup(context, database)
                Result.success(restoredTotal)
            } else {
                Result.failure(Exception("No cloud backup records found on Firebase for account."))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cloud restore error: ${e.message}", e)
            Result.failure(e)
        }
    }
}
