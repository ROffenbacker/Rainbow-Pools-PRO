package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PoolApplication
import com.example.data.model.EmailConfig
import com.example.util.DailyDispatchCacheManager
import com.example.util.DirectEmailSender
import com.example.util.EmailCredentialsStore
import com.example.util.EmailDispatchResult
import com.example.util.ReportShareHelper
import java.util.concurrent.TimeUnit

/**
 * Durable background synchronization worker powered by AndroidX WorkManager.
 *
 * Automatically wakes up as soon as cellular or Wi-Fi connectivity returns—even if the
 * technician backgrounded or closed the app while driving out of a dead-zone neighborhood—and
 * flushes all queued service reports, proof photos, water chemistry readings, route stops,
 * repair work orders, and deferred customer report emails.
 */
class OfflineSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PoolApplication ?: return Result.success()
        val repository = app.repository
        val database = app.database

        if (!repository.isOnline()) {
            return Result.retry()
        }

        return try {
            // 1. Sync repair work orders & core SQLite <-> Firestore collections (with deduplication)
            runCatching { repository.syncWorkOrdersWithCloudAndLocal() }
            val syncedOk = repository.syncPendingDataNow()
            runCatching { repository.syncCompanyParametersFromCloud() }

            // 2. Flush any deferred customer service report emails queued while offline for the active tenant
            val activeTenantId = repository.activeTenantId.value
            val emailsClean = flushQueuedOfflineEmails(app, database, activeTenantId)

            repository.updatePendingSyncCount()

            if (syncedOk && emailsClean) {
                Result.success()
            } else if (runAttemptCount < MAX_RETRY_ATTEMPTS && (repository.hasQueuedOfflineItems() || !syncedOk || !emailsClean)) {
                Result.retry()
            } else {
                Result.failure()
            }
        } catch (e: Exception) {
            Log.w(TAG, "OfflineSyncWorker encountered error (attempt=$runAttemptCount): ${e.message}")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private suspend fun flushQueuedOfflineEmails(
        app: PoolApplication,
        database: com.example.data.local.PoolDatabase,
        tenantId: String
    ): Boolean {
        val pendingEmails = DailyDispatchCacheManager.getPendingEmailDispatches(app, tenantId)
        if (pendingEmails.isEmpty()) return true

        val emailConfig = EmailCredentialsStore(app).loadConfig()
        if (!emailConfig.isConfiguredForDirectSend) return true

        val stripeConfig = database.stripeConfigDao().getConfigDirect()
        val companyName = emailConfig.senderName.ifBlank {
            stripeConfig?.companyName ?: EmailConfig.DEFAULT_SENDER_NAME
        }
        val phone = stripeConfig?.companyPhone?.ifBlank { "(813) 701-4485" } ?: "(813) 701-4485"
        val params = app.repository.companyParameters.value

        var allSucceeded = true
        for (queued in pendingEmails) {
            val report = database.serviceReportDao().getReportById(queued.reportId)
            if (report == null) {
                Log.w(TAG, "Queued offline email ${queued.reportId} references missing report; recording failure instead of sent.")
                DailyDispatchCacheManager.markOfflineEmailFailed(
                    context = app,
                    reportId = queued.reportId,
                    reason = "Service report missing locally; email was not sent.",
                    tenantId = tenantId
                )
                allSucceeded = false
                continue
            }
            val reportTenant = report.tenantId.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
            if (reportTenant != tenantId) {
                Log.w(TAG, "Blocked cross-tenant offline email dispatch for ${queued.reportId} (expected=$tenantId, actual=$reportTenant)")
                DailyDispatchCacheManager.markOfflineEmailFailed(
                    context = app,
                    reportId = queued.reportId,
                    reason = "Tenant scope mismatch; email was not sent.",
                    tenantId = tenantId
                )
                allSucceeded = false
                continue
            }
            val html = ReportShareHelper.formatHtmlReport(
                report = report,
                context = app,
                companyName = companyName,
                parameters = params,
                senderEmail = emailConfig.senderEmail,
                companyPhone = phone,
                inlineCidId = ReportShareHelper.POOL_PROOF_CID
            )
            val text = ReportShareHelper.formatReportText(
                report = report,
                companyName = companyName,
                parameters = params,
                senderEmail = emailConfig.senderEmail,
                companyPhone = phone
            )
            val inlineImage = ReportShareHelper.buildReportInlineAttachment(
                context = app,
                report = report,
                contentId = ReportShareHelper.POOL_PROOF_CID
            )
            val sendResult = DirectEmailSender.sendHtmlEmail(
                config = emailConfig,
                toEmail = queued.customerEmail,
                subject = "Your Pool Is Now Sparkling Clean! - $companyName",
                plainText = text,
                htmlBody = html,
                inlineImages = listOf(inlineImage)
            )
            if (sendResult is EmailDispatchResult.Success) {
                app.repository.markReportSent(report.id)
                DailyDispatchCacheManager.markOfflineEmailSent(app, queued.reportId, tenantId)
            } else {
                allSucceeded = false
            }
        }
        return allSucceeded
    }

    companion object {
        private const val TAG = "OfflineSyncWorker"
        private const val UNIQUE_SYNC_WORK_NAME = "rainbow_pools_offline_reconnect_sync"
        private const val MAX_RETRY_ATTEMPTS = 5

        /**
         * Enqueues a network-constrained WorkManager job that fires automatically as soon as
         * connectivity returns. Safe to call in unit/Robolectric environments where WorkManager
         * may not be initialized.
         */
        fun enqueueOnReconnect(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        15,
                        TimeUnit.SECONDS
                    )
                    .build()

                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        UNIQUE_SYNC_WORK_NAME,
                        ExistingWorkPolicy.KEEP,
                        request
                    )
            }.onFailure { err ->
                Log.d(TAG, "WorkManager schedule skipped in current environment: ${err.message}")
            }
        }
    }
}
