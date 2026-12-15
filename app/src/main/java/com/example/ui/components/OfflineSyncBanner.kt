package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.SyncInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OfflineSyncBanner(
    syncInfo: SyncInfo,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOffline = !syncInfo.isOnline
    val hasPending = syncInfo.pendingCount > 0
    val lastSyncLabel = remember(syncInfo.lastSyncTimestamp) {
        if (syncInfo.lastSyncTimestamp > 0L) {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(syncInfo.lastSyncTimestamp))
        } else {
            "Local cache active"
        }
    }
    val queueBreakdown = remember(
        syncInfo.pendingReportsCount,
        syncInfo.pendingPhotosCount,
        syncInfo.pendingReadingsCount,
        syncInfo.pendingEmailsCount,
        syncInfo.pendingStopsCount,
        syncInfo.pendingCount
    ) {
        buildList {
            if (syncInfo.pendingReportsCount > 0) add("${syncInfo.pendingReportsCount} report${if (syncInfo.pendingReportsCount == 1) "" else "s"}")
            if (syncInfo.pendingPhotosCount > 0) add("${syncInfo.pendingPhotosCount} photo${if (syncInfo.pendingPhotosCount == 1) "" else "s"}")
            if (syncInfo.pendingReadingsCount > 0) add("${syncInfo.pendingReadingsCount} reading${if (syncInfo.pendingReadingsCount == 1) "" else "s"}")
            if (syncInfo.pendingEmailsCount > 0) add("${syncInfo.pendingEmailsCount} email${if (syncInfo.pendingEmailsCount == 1) "" else "s"}")
            if (isEmpty() && syncInfo.pendingStopsCount > 0) add("${syncInfo.pendingStopsCount} stop${if (syncInfo.pendingStopsCount == 1) "" else "s"}")
            if (isEmpty() && syncInfo.pendingCount > 0) add("${syncInfo.pendingCount} update${if (syncInfo.pendingCount == 1) "" else "s"}")
        }.joinToString(" • ")
    }

    val containerColor = when {
        isOffline -> Color(0xFFFFF3E0)
        hasPending -> Color(0xFFE1F5FE)
        else -> Color(0xFFE8F5E9)
    }
    val borderColor = when {
        isOffline -> Color(0xFFFFB74D)
        hasPending -> Color(0xFF81D4FA)
        else -> Color(0xFFA5D6A7)
    }
    val primaryTextColor = when {
        isOffline -> Color(0xFFBF360C)
        hasPending -> Color(0xFF01579B)
        else -> Color(0xFF1B5E20)
    }
    val secondaryTextColor = when {
        isOffline -> Color(0xFFE65100)
        hasPending -> Color(0xFF0277BD)
        else -> Color(0xFF2E7D32)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sync_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (syncInfo.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = primaryTextColor
                    )
                } else {
                    Icon(
                        imageVector = when {
                            isOffline -> Icons.Default.CloudOff
                            hasPending -> Icons.Default.CloudSync
                            else -> Icons.Default.CloudDone
                        },
                        contentDescription = "Offline and Cloud Sync Status",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = when {
                            isOffline && hasPending -> "Offline Mode • Queued ($queueBreakdown)"
                            isOffline -> "Offline Ready • ${syncInfo.cachedDispatchStopsCount} daily stops cached"
                            syncInfo.isSyncing -> "Auto-syncing queued field data..."
                            hasPending -> "Queued for Sync • $queueBreakdown"
                            else -> "Live Cloud Synced • Up to date"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor
                    )
                    Text(
                        text = when {
                            isOffline && hasPending -> "Auto-syncs when cellular/Wi-Fi signal returns"
                            isOffline -> "Reports, photos & chemistry save locally • Last sync: $lastSyncLabel"
                            hasPending -> "Auto-sync active • Last sync: $lastSyncLabel"
                            else -> "Last cloud sync: $lastSyncLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor
                    )
                }
            }

            if (syncInfo.isOnline && (hasPending || !syncInfo.isSyncing)) {
                TextButton(
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("sync_now_button")
                ) {
                    Text(
                        text = if (syncInfo.isSyncing) "Syncing..." else "Sync Now",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                }
            }
        }
    }
}
