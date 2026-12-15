package com.example.util

/**
 * Unified timestamp reconciliation policy shared across Room SQLite, Wi-Fi Desktop Admin JSON sync,
 * Firebase Firestore two-way sync, and real-time snapshot listeners.
 *
 * Core invariants:
 * 1. Unedited defaults and seeded sample rows (timestamp <= 1000L) NEVER overwrite real edits (> 1000L).
 * 2. Real edits (> 1000L) ALWAYS beat unedited defaults / seeded rows (<= 1000L).
 * 3. Older snapshots or payloads NEVER overwrite strictly newer edits.
 * 4. Pending/unsynced local edits are protected against equal-or-older or unstamped remote payloads.
 * 5. Stale Firestore cache snapshots (fromCache = true) NEVER overwrite equal-or-newer local records.
 * 6. Deletion tombstones prevent stale records from resurrecting deleted items unless recreated later.
 */
object SyncTimestampPolicy {
    const val SEEDED_TIMESTAMP_THRESHOLD: Long = 1000L

    fun isSeededOrDefault(timestampMillis: Long): Boolean = timestampMillis <= SEEDED_TIMESTAMP_THRESHOLD

    fun isDeletedByTombstone(deletedAtMillis: Long, incomingTimestampMillis: Long): Boolean {
        if (deletedAtMillis <= 0L) return false
        return isSeededOrDefault(incomingTimestampMillis) || deletedAtMillis >= incomingTimestampMillis
    }

    /**
     * Decides whether an incoming record (from Firestore, cloud backup, or Wi-Fi Desktop Admin)
     * should replace the current local record.
     */
    fun shouldAdoptIncoming(
        localTs: Long?,
        incomingTs: Long,
        localUnsynced: Boolean = false,
        fromCache: Boolean = false,
        isPriorityIncoming: Boolean = false
    ): Boolean {
        if (isPriorityIncoming) return true
        if (localTs == null) return true

        val localIsSeed = isSeededOrDefault(localTs)
        val incomingIsSeed = isSeededOrDefault(incomingTs)

        // Never let an unstamped/default/seeded payload overwrite a real local record
        if (incomingIsSeed && !localIsSeed) return false

        // Pending/unsynced local edits are protected unless incoming is strictly newer (and not a default)
        if (localUnsynced && (localTs >= incomingTs || incomingIsSeed)) return false

        // A real timestamped incoming record always overrides an unedited seeded/default row
        if (localIsSeed && !incomingIsSeed) return true

        // Stale Firestore cache snapshots never overwrite an equal-or-newer local record
        if (fromCache && !localIsSeed && incomingTs <= localTs) return false

        // Never let an older snapshot overwrite a strictly newer local edit
        if (!localIsSeed && localTs > incomingTs) return false

        // Strictly newer incoming wins; equal timestamps adopt only from authoritative non-cache sources
        // when local has no pending unsynced edits
        return incomingTs > localTs || (!fromCache && !localUnsynced && incomingTs == localTs)
    }

    /**
     * Decides whether the local record should be pushed UP to Firestore to repair a missing,
     * default, or older cloud document.
     */
    fun shouldPushLocalToRemote(
        localTs: Long,
        remoteTs: Long?,
        localUnsynced: Boolean = false
    ): Boolean {
        val localIsSeed = isSeededOrDefault(localTs)
        if (remoteTs == null) {
            return !localIsSeed || localUnsynced
        }
        val remoteIsSeed = isSeededOrDefault(remoteTs)

        // Never overwrite a real remote record with an unedited seeded default
        if (localIsSeed && !localUnsynced && !remoteIsSeed) return false

        // Push if local has unsynced edits that are at least as new as remote (or remote is a default)
        if (localUnsynced && (localTs >= remoteTs || remoteIsSeed)) return true

        // Push if local has a real edit that is strictly newer than remote (or remote is unstamped/default)
        return !localIsSeed && (localTs > remoteTs || remoteIsSeed)
    }

    /**
     * Computes the canonical timestamp to store when adopting an incoming record, without
     * fabricating System.currentTimeMillis() for unstamped/default incoming rows.
     */
    fun effectiveIncomingTimestamp(
        incomingTs: Long,
        existingTs: Long?,
        isPriorityIncoming: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return when {
            isPriorityIncoming -> maxOf(incomingTs, nowMillis, (existingTs ?: 0L) + 1L)
            incomingTs > SEEDED_TIMESTAMP_THRESHOLD -> incomingTs
            existingTs != null && existingTs > SEEDED_TIMESTAMP_THRESHOLD -> existingTs
            else -> incomingTs.coerceAtLeast(0L)
        }
    }
}
