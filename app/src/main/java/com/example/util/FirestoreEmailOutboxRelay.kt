package com.example.util

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.R
import com.example.data.repository.OperationType
import com.example.data.repository.handleFirestoreError
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Collections

/**
 * Listens to `users/{uid}/email_outbox` for `PENDING` branded HTML email jobs queued from the
 * hosted Netlify Web Admin Portal (`https://rainbowpools.netlify.app`), atomically claims each
 * job in a Firestore transaction (`PENDING -> PROCESSING`), dispatches the full branded HTML email
 * directly via [DirectEmailSender] using the user's saved Android SMTP credentials, and writes back
 * `SENT` or `FAILED` status so the web portal receives live delivery confirmation.
 */
class FirestoreEmailOutboxRelay(
    private val context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val inFlightIds = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var activeUid: String? = null
    private var registration: ListenerRegistration? = null

    fun startForUser(uid: String) {
        if (uid.isBlank()) return
        val isRobolectric = Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (isRobolectric) return
        synchronized(lock) {
            if (activeUid == uid && registration != null) return
            stopLocked()
            if (FirebaseApp.getApps(appContext).isEmpty()) return
            val db = runCatching {
                val dbId = appContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId)
            }.getOrNull() ?: return

            activeUid = uid
            val colPath = "users/$uid/email_outbox"
            registration = db.collection("users")
                .document(uid)
                .collection("email_outbox")
                .whereEqualTo("status", STATUS_PENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, colPath)
                        return@addSnapshotListener
                    }
                    if (snapshot == null || snapshot.isEmpty) return@addSnapshotListener
                    for (doc in snapshot.documents) {
                        processPendingDocument(db, uid, doc)
                    }
                }
            Log.i(TAG, "Cloud Email Outbox Relay attached for uid=$uid")
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        runCatching { registration?.remove() }
        registration = null
        activeUid = null
    }

    private fun processPendingDocument(
        db: FirebaseFirestore,
        uid: String,
        doc: DocumentSnapshot
    ) {
        val jobId = doc.id
        if (!inFlightIds.add(jobId)) return

        scope.launch {
            val docPath = "users/$uid/email_outbox/$jobId"
            val docRef = db.collection("users")
                .document(uid)
                .collection("email_outbox")
                .document(jobId)

            try {
                // Skip stale abandoned jobs older than 6 hours to prevent surprise delayed blasts
                val createdAtMillis = (doc.get("createdAtMillis") as? Number)?.toLong() ?: 0L
                val now = System.currentTimeMillis()
                if (createdAtMillis > 0L && now - createdAtMillis > MAX_JOB_AGE_MS) {
                    markJobFailed(
                        docRef = docRef,
                        docPath = docPath,
                        errorMessage = "Queued email expired before Android device came online."
                    )
                    return@launch
                }

                // Atomically claim PENDING -> PROCESSING so no email is ever sent twice
                val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60).ifBlank { "Android" }
                val claimed = try {
                    db.runTransaction { tx ->
                        val snap = tx.get(docRef)
                        val currentStatus = snap.getString("status").orEmpty()
                        if (currentStatus != STATUS_PENDING) {
                            false
                        } else {
                            tx.update(
                                docRef,
                                mapOf(
                                    "status" to STATUS_PROCESSING,
                                    "processedByDevice" to deviceLabel,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            true
                        }
                    }.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.UPDATE, docPath)
                    false
                }

                if (!claimed) return@launch

                val toEmail = doc.getString("toEmail").orEmpty().trim()
                val subject = doc.getString("subject").orEmpty().trim()
                val htmlBody = doc.getString("htmlBody").orEmpty()
                val plainText = doc.getString("plainText").orEmpty()

                if (toEmail.isBlank() || subject.isBlank() || (htmlBody.isBlank() && plainText.isBlank())) {
                    markJobFailed(docRef, docPath, "Email job is missing recipient, subject, or content.")
                    return@launch
                }

                val emailConfig = EmailCredentialsStore(appContext).loadConfig()
                if (!emailConfig.isConfiguredForDirectSend) {
                    markJobFailed(
                        docRef = docRef,
                        docPath = docPath,
                        errorMessage = "Direct Email App Password is not configured yet in Android Settings -> Direct Email Setup."
                    )
                    return@launch
                }

                when (val dispatchResult = DirectEmailSender.sendHtmlEmail(
                    config = emailConfig,
                    toEmail = toEmail,
                    subject = subject,
                    plainText = plainText,
                    htmlBody = htmlBody
                )) {
                    is EmailDispatchResult.Success -> {
                        try {
                            docRef.update(
                                mapOf(
                                    "status" to STATUS_SENT,
                                    "senderEmail" to dispatchResult.sender,
                                    "deliveredRecipient" to dispatchResult.recipient,
                                    "sentAtMillis" to System.currentTimeMillis(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            Log.i(TAG, "Relayed branded HTML email job=$jobId to ${dispatchResult.recipient} from ${dispatchResult.sender}")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            handleFirestoreError(e, OperationType.UPDATE, docPath)
                        }
                    }

                    is EmailDispatchResult.Failure -> {
                        markJobFailed(
                            docRef = docRef,
                            docPath = docPath,
                            errorMessage = dispatchResult.userMessage.take(400)
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected relay error for job=$jobId: ${e.message}", e)
                markJobFailed(
                    docRef = docRef,
                    docPath = docPath,
                    errorMessage = (e.localizedMessage ?: "Unexpected Android SMTP relay error.").take(400)
                )
            } finally {
                inFlightIds.remove(jobId)
            }
        }
    }

    private suspend fun markJobFailed(
        docRef: DocumentReference,
        docPath: String,
        errorMessage: String
    ) {
        try {
            docRef.update(
                mapOf(
                    "status" to STATUS_FAILED,
                    "errorMessage" to errorMessage.take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
        }
    }

    companion object {
        private const val TAG = "EmailOutboxRelay"
        private const val STATUS_PENDING = "PENDING"
        private const val STATUS_PROCESSING = "PROCESSING"
        private const val STATUS_SENT = "SENT"
        private const val STATUS_FAILED = "FAILED"
        private const val MAX_JOB_AGE_MS = 6L * 60L * 60L * 1000L
    }
}
