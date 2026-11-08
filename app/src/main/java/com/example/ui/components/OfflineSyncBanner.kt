package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.SyncInfo

@Composable
fun OfflineSyncBanner(
    syncInfo: SyncInfo,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOffline = !syncInfo.isOnline
    val hasPending = syncInfo.pendingCount > 0

    Surface(
        color = when {
            isOffline -> Color(0xFFFFF3E0)
            hasPending -> Color(0xFFE1F5FE)
            else -> Color(0xFFE8F5E9)
        },
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth().testTag("sync_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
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
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = when {
                            isOffline -> Icons.Default.CloudOff
                            hasPending -> Icons.Default.CloudSync
                            else -> Icons.Default.CloudDone
                        },
                        contentDescription = "Sync State",
                        tint = when {
                            isOffline -> Color(0xFFE65100)
                            hasPending -> Color(0xFF0277BD)
                            else -> Color(0xFF2E7D32)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = when {
                        isOffline -> "Offline Mode (${syncInfo.pendingCount} queued locally)"
                        syncInfo.isSyncing -> "Syncing data with cloud..."
                        hasPending -> "${syncInfo.pendingCount} items pending cloud sync"
                        else -> "Cloud synced (Real-time active)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        isOffline -> Color(0xFFBF360C)
                        hasPending -> Color(0xFF01579B)
                        else -> Color(0xFF1B5E20)
                    }
                )
            }

            if (syncInfo.isOnline && (hasPending || !syncInfo.isSyncing)) {
                TextButton(
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("sync_now_button")
                ) {
                    Text(
                        text = if (syncInfo.isSyncing) "Syncing..." else "Sync Now",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
