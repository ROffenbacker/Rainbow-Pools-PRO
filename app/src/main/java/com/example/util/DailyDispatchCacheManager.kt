package com.example.util

import android.content.Context
import android.util.Base64
import com.example.data.model.Customer
import com.example.data.model.RouteStop
import com.example.data.model.TenantConstants
import com.example.data.model.WeeklyProgressCalculator
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages durable offline-first field caches in device-local SharedPreferences,
 * strictly partitioned per company (`tenantId`) so switching tenants never leaks
 * cached stops, photos, or email queues across organizations:
 * 1. Daily Dispatch Snapshot: caches today's ordered stops (gate codes, pet warnings, addresses,
 *    pool specs, notes, and completion state) so technicians have instant offline access in poor
 *    or zero cellular reception neighborhoods.
 * 2. Offline Photo Proof Sync Queue: tracks locally captured service photos awaiting compressed
 *    cloud proof upload (`photoDataUrl`) alongside their parent ServiceReport.
 * 3. Offline Customer Email Queue: queues direct report emails triggered while offline so they
 *    dispatch automatically once connectivity returns.
 */
object DailyDispatchCacheManager {

    private const val PREFS_NAME = "offline_field_dispatch_cache"
    private const val KEY_DISPATCH_SNAPSHOT_JSON = "daily_dispatch_snapshot_json"
    private const val KEY_DISPATCH_DAY = "daily_dispatch_day"
    private const val KEY_DISPATCH_DATE_KEY = "daily_dispatch_date_key"
    private const val KEY_DISPATCH_STOP_COUNT = "daily_dispatch_stop_count"
    private const val KEY_DISPATCH_CACHED_AT = "daily_dispatch_cached_at"
    private const val KEY_PENDING_PHOTO_QUEUE_JSON = "pending_photo_sync_queue_json"
    private const val KEY_PENDING_EMAIL_QUEUE_JSON = "pending_email_sync_queue_json"
    private const val KEY_FAILED_EMAIL_QUEUE_JSON = "failed_email_sync_queue_json"

    private val dateKeyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    data class DispatchCacheStatus(
        val cachedDay: String = "",
        val cachedDateKey: String = "",
        val stopCount: Int = 0,
        val cachedAtMillis: Long = 0L
    ) {
        val isCachedForToday: Boolean
            get() {
                if (cachedAtMillis <= 0L) return false
                val todayKey = dateKeyFormat.get()?.format(Date()) ?: ""
                return cachedDateKey == todayKey
            }
    }

    data class PendingPhotoUpload(
        val reportId: String,
        val customerId: String,
        val photoUri: String,
        val queuedAtMillis: Long,
        val retryCount: Int = 0
    )

    data class PendingEmailDispatch(
        val reportId: String,
        val customerEmail: String,
        val customerName: String,
        val queuedAtMillis: Long,
        val retryCount: Int = 0
    )

    data class FailedEmailDispatch(
        val reportId: String,
        val customerEmail: String,
        val customerName: String,
        val reason: String,
        val failedAtMillis: Long
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun normalizeTenant(tenantId: String): String =
        tenantId.trim().ifBlank { TenantConstants.FOUNDING_TENANT_ID }

    private fun scopedKey(baseKey: String, tenantId: String): String {
        val normalized = normalizeTenant(tenantId)
        if (normalized == TenantConstants.FOUNDING_TENANT_ID) {
            return baseKey
        }
        val safeTenant = normalized.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(48)
        return "t_${safeTenant}_$baseKey"
    }

    /**
     * Persists a lightweight, self-contained daily dispatch cache snapshot for [dayOfWeek]
     * scoped to [tenantId] whenever routes are loaded or synced.
     */
    fun cacheDailyDispatch(
        context: Context,
        dayOfWeek: String,
        customers: List<Customer>,
        routeStops: List<RouteStop>,
        nowMillis: Long = System.currentTimeMillis(),
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): DispatchCacheStatus {
        val resolvedTenant = normalizeTenant(tenantId)
        val normalizedDay = dayOfWeek.trim().ifBlank { "Monday" }
        val activeDayCustomers = customers
            .filter {
                it.isActive &&
                    normalizeTenant(it.tenantId) == resolvedTenant &&
                    WeeklyProgressCalculator.matchesDay(it.serviceDayOfWeek, normalizedDay)
            }
            .sortedWith(
                compareBy<Customer>(
                    { if (it.stopOrder > 0) it.stopOrder else Int.MAX_VALUE },
                    { it.name.lowercase(Locale.US) },
                    { it.id }
                )
            )
        val stopByCustomer = routeStops
            .filter {
                normalizeTenant(it.tenantId) == resolvedTenant &&
                    WeeklyProgressCalculator.matchesDay(it.dayOfWeek, normalizedDay)
            }
            .associateBy { it.customerId }

        val stopsArray = JSONArray()
        for ((idx, cust) in activeDayCustomers.withIndex()) {
            val stop = stopByCustomer[cust.id]
            stopsArray.put(
                JSONObject().apply {
                    put("tenantId", resolvedTenant)
                    put("customerId", cust.id)
                    put("name", cust.name)
                    put("address", cust.address)
                    put("phone", cust.phone)
                    put("gateCode", cust.gateCode)
                    put("petWarning", cust.petWarning)
                    put("poolGallons", cust.poolGallons)
                    put("poolType", cust.poolType)
                    put("propertyType", cust.propertyType)
                    put("commercialFacilityName", cust.commercialFacilityName)
                    put("pumpRoomCode", cust.pumpRoomCode)
                    put("assignedTechnician", cust.assignedTechnician)
                    put("stopOrder", if (cust.stopOrder > 0) cust.stopOrder else idx + 1)
                    put("notes", cust.notes)
                    put("isCompleted", stop?.isCompleted ?: false)
                }
            )
        }

        val dateKey = dateKeyFormat.get()?.format(Date(nowMillis)) ?: ""
        val snapshotObj = JSONObject().apply {
            put("tenantId", resolvedTenant)
            put("dayOfWeek", normalizedDay)
            put("dateKey", dateKey)
            put("cachedAtMillis", nowMillis)
            put("stopCount", activeDayCustomers.size)
            put("stops", stopsArray)
        }

        prefs(context).edit()
            .putString(scopedKey(KEY_DISPATCH_SNAPSHOT_JSON, resolvedTenant), snapshotObj.toString())
            .putString(scopedKey(KEY_DISPATCH_DAY, resolvedTenant), normalizedDay)
            .putString(scopedKey(KEY_DISPATCH_DATE_KEY, resolvedTenant), dateKey)
            .putInt(scopedKey(KEY_DISPATCH_STOP_COUNT, resolvedTenant), activeDayCustomers.size)
            .putLong(scopedKey(KEY_DISPATCH_CACHED_AT, resolvedTenant), nowMillis)
            .apply()

        return DispatchCacheStatus(
            cachedDay = normalizedDay,
            cachedDateKey = dateKey,
            stopCount = activeDayCustomers.size,
            cachedAtMillis = nowMillis
        )
    }

    fun getDispatchCacheStatus(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): DispatchCacheStatus {
        val resolvedTenant = normalizeTenant(tenantId)
        val p = prefs(context)
        return DispatchCacheStatus(
            cachedDay = p.getString(scopedKey(KEY_DISPATCH_DAY, resolvedTenant), "") ?: "",
            cachedDateKey = p.getString(scopedKey(KEY_DISPATCH_DATE_KEY, resolvedTenant), "") ?: "",
            stopCount = p.getInt(scopedKey(KEY_DISPATCH_STOP_COUNT, resolvedTenant), 0),
            cachedAtMillis = p.getLong(scopedKey(KEY_DISPATCH_CACHED_AT, resolvedTenant), 0L)
        )
    }

    fun getCachedDispatchSnapshotJson(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): String? =
        prefs(context).getString(scopedKey(KEY_DISPATCH_SNAPSHOT_JSON, normalizeTenant(tenantId)), null)

    // ------------------------------------------------------------------------
    // Offline Photo Proof Sync Queue
    // ------------------------------------------------------------------------

    fun enqueuePhotoSync(
        context: Context,
        reportId: String,
        customerId: String,
        photoUri: String,
        nowMillis: Long = System.currentTimeMillis(),
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank() || photoUri.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val current = getPendingPhotoUploads(context, resolvedTenant).associateBy { it.reportId }.toMutableMap()
        current[reportId] = PendingPhotoUpload(
            reportId = reportId,
            customerId = customerId,
            photoUri = photoUri,
            queuedAtMillis = nowMillis,
            retryCount = 0
        )
        savePendingPhotoUploads(context, current.values.toList(), resolvedTenant)
    }

    fun markPhotoSynced(
        context: Context,
        reportId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val remaining = getPendingPhotoUploads(context, resolvedTenant).filterNot { it.reportId == reportId }
        savePendingPhotoUploads(context, remaining, resolvedTenant)
    }

    fun getPendingPhotoUploads(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): List<PendingPhotoUpload> {
        val raw = prefs(context).getString(scopedKey(KEY_PENDING_PHOTO_QUEUE_JSON, normalizeTenant(tenantId)), null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val reportId = obj.optString("reportId", "")
                    val photoUri = obj.optString("photoUri", "")
                    if (reportId.isNotBlank() && photoUri.isNotBlank()) {
                        add(
                            PendingPhotoUpload(
                                reportId = reportId,
                                customerId = obj.optString("customerId", ""),
                                photoUri = photoUri,
                                queuedAtMillis = obj.optLong("queuedAtMillis", 0L),
                                retryCount = obj.optInt("retryCount", 0)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePendingPhotoUploads(
        context: Context,
        items: List<PendingPhotoUpload>,
        tenantId: String
    ) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("reportId", item.reportId)
                    put("customerId", item.customerId)
                    put("photoUri", item.photoUri)
                    put("queuedAtMillis", item.queuedAtMillis)
                    put("retryCount", item.retryCount)
                }
            )
        }
        prefs(context).edit()
            .putString(scopedKey(KEY_PENDING_PHOTO_QUEUE_JSON, tenantId), arr.toString())
            .apply()
    }

    /**
     * Compresses a local service photo URI into a compact JPEG data URL (`<= 220 KB`) safe for
     * cross-device Firestore proof sync without hitting document size limits.
     */
    fun buildCompactPhotoDataUrl(context: Context, photoUri: String?): String? {
        if (photoUri.isNullOrBlank()) return null
        if (photoUri.startsWith("data:image/")) {
            return photoUri.takeIf { it.length <= 240_000 }
        }
        val bytes = ReportShareHelper.getPhotoJpegBytes(
            context = context,
            photoUriString = photoUri,
            maxWidth = 640,
            quality = 68
        ) ?: return null
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val dataUrl = "data:image/jpeg;base64,$encoded"
        if (dataUrl.length <= 240_000) return dataUrl

        // Second pass with stronger compression if image was unusually dense
        val smallerBytes = ReportShareHelper.getPhotoJpegBytes(
            context = context,
            photoUriString = photoUri,
            maxWidth = 440,
            quality = 54
        ) ?: return null
        val smallerUrl = "data:image/jpeg;base64,${Base64.encodeToString(smallerBytes, Base64.NO_WRAP)}"
        return smallerUrl.takeIf { it.length <= 240_000 }
    }

    // ------------------------------------------------------------------------
    // Offline Customer Email Queue
    // ------------------------------------------------------------------------

    fun enqueueOfflineEmail(
        context: Context,
        reportId: String,
        customerEmail: String,
        customerName: String,
        nowMillis: Long = System.currentTimeMillis(),
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank() || customerEmail.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val current = getPendingEmailDispatches(context, resolvedTenant).associateBy { it.reportId }.toMutableMap()
        current[reportId] = PendingEmailDispatch(
            reportId = reportId,
            customerEmail = customerEmail.trim(),
            customerName = customerName.trim(),
            queuedAtMillis = nowMillis,
            retryCount = 0
        )
        savePendingEmailDispatches(context, current.values.toList(), resolvedTenant)
    }

    fun markOfflineEmailSent(
        context: Context,
        reportId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val remaining = getPendingEmailDispatches(context, resolvedTenant).filterNot { it.reportId == reportId }
        savePendingEmailDispatches(context, remaining, resolvedTenant)
    }

    fun getPendingEmailDispatches(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): List<PendingEmailDispatch> {
        val raw = prefs(context).getString(scopedKey(KEY_PENDING_EMAIL_QUEUE_JSON, normalizeTenant(tenantId)), null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val reportId = obj.optString("reportId", "")
                    val email = obj.optString("customerEmail", "")
                    if (reportId.isNotBlank() && email.isNotBlank()) {
                        add(
                            PendingEmailDispatch(
                                reportId = reportId,
                                customerEmail = email,
                                customerName = obj.optString("customerName", ""),
                                queuedAtMillis = obj.optLong("queuedAtMillis", 0L),
                                retryCount = obj.optInt("retryCount", 0)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun markOfflineEmailFailed(
        context: Context,
        reportId: String,
        reason: String,
        nowMillis: Long = System.currentTimeMillis(),
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val pending = getPendingEmailDispatches(context, resolvedTenant)
        val matched = pending.firstOrNull { it.reportId == reportId }
        val remaining = pending.filterNot { it.reportId == reportId }
        savePendingEmailDispatches(context, remaining, resolvedTenant)

        val currentFailed = getFailedEmailDispatches(context, resolvedTenant)
            .associateBy { it.reportId }
            .toMutableMap()
        currentFailed[reportId] = FailedEmailDispatch(
            reportId = reportId,
            customerEmail = matched?.customerEmail.orEmpty(),
            customerName = matched?.customerName.orEmpty(),
            reason = reason.trim().ifBlank { "Offline email could not be sent" }.take(240),
            failedAtMillis = nowMillis
        )
        saveFailedEmailDispatches(context, currentFailed.values.toList(), resolvedTenant)
    }

    fun getFailedEmailDispatches(
        context: Context,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): List<FailedEmailDispatch> {
        val raw = prefs(context).getString(scopedKey(KEY_FAILED_EMAIL_QUEUE_JSON, normalizeTenant(tenantId)), null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val reportId = obj.optString("reportId", "")
                    if (reportId.isNotBlank()) {
                        add(
                            FailedEmailDispatch(
                                reportId = reportId,
                                customerEmail = obj.optString("customerEmail", ""),
                                customerName = obj.optString("customerName", ""),
                                reason = obj.optString("reason", ""),
                                failedAtMillis = obj.optLong("failedAtMillis", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearFailedOfflineEmail(
        context: Context,
        reportId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ) {
        if (reportId.isBlank()) return
        val resolvedTenant = normalizeTenant(tenantId)
        val remaining = getFailedEmailDispatches(context, resolvedTenant).filterNot { it.reportId == reportId }
        saveFailedEmailDispatches(context, remaining, resolvedTenant)
    }

    private fun savePendingEmailDispatches(
        context: Context,
        items: List<PendingEmailDispatch>,
        tenantId: String
    ) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("reportId", item.reportId)
                    put("customerEmail", item.customerEmail)
                    put("customerName", item.customerName)
                    put("queuedAtMillis", item.queuedAtMillis)
                    put("retryCount", item.retryCount)
                }
            )
        }
        prefs(context).edit()
            .putString(scopedKey(KEY_PENDING_EMAIL_QUEUE_JSON, tenantId), arr.toString())
            .apply()
    }

    private fun saveFailedEmailDispatches(
        context: Context,
        items: List<FailedEmailDispatch>,
        tenantId: String
    ) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("reportId", item.reportId)
                    put("customerEmail", item.customerEmail)
                    put("customerName", item.customerName)
                    put("reason", item.reason)
                    put("failedAtMillis", item.failedAtMillis)
                }
            )
        }
        prefs(context).edit()
            .putString(scopedKey(KEY_FAILED_EMAIL_QUEUE_JSON, tenantId), arr.toString())
            .apply()
    }
}
