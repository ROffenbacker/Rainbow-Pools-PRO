package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.NotificationCategory
import com.example.util.NotificationCenterSnapshot
import com.example.util.NotificationPriority
import com.example.util.UnifiedNotificationItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NotifToneColors(
    val accent: androidx.compose.ui.graphics.Color,
    val container: androidx.compose.ui.graphics.Color
)

@Composable
private fun notifToneColors(tone: ElevateStatusTone): NotifToneColors {
    val isDark = LocalIsDarkTheme.current
    return when (tone) {
        ElevateStatusTone.CRITICAL -> NotifToneColors(
            accent = if (isDark) androidx.compose.ui.graphics.Color(0xFFF87171) else androidx.compose.ui.graphics.Color(0xFFDC2626),
            container = if (isDark) androidx.compose.ui.graphics.Color(0xFF7F1D1D).copy(alpha = 0.55f) else androidx.compose.ui.graphics.Color(0xFFFEF2F2)
        )
        ElevateStatusTone.WARNING -> NotifToneColors(
            accent = if (isDark) androidx.compose.ui.graphics.Color(0xFFFBBF24) else androidx.compose.ui.graphics.Color(0xFFD97706),
            container = if (isDark) androidx.compose.ui.graphics.Color(0xFF78350F).copy(alpha = 0.50f) else androidx.compose.ui.graphics.Color(0xFFFFFBEB)
        )
        else -> NotifToneColors(
            accent = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        )
    }
}

private enum class NotificationFeedFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    URGENT("Urgent"),
    HIGH("High"),
    NORMAL("Normal")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationCenterTab(
    snapshot: NotificationCenterSnapshot,
    onMarkRead: (String, Boolean) -> Unit,
    onMarkAllRead: (List<String>) -> Unit,
    onResetReadMarks: () -> Unit,
    onToggleCategoryPreference: (NotificationCategory, Boolean) -> Unit,
    onTriggerItemAction: (UnifiedNotificationItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeFilter by remember { mutableStateOf(NotificationFeedFilter.ALL) }
    var showPreferences by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }

    val filteredItems = remember(snapshot.items, activeFilter) {
        when (activeFilter) {
            NotificationFeedFilter.ALL -> snapshot.items
            NotificationFeedFilter.UNREAD -> snapshot.items.filter { !it.isRead }
            NotificationFeedFilter.URGENT -> snapshot.items.filter { it.priority == NotificationPriority.URGENT }
            NotificationFeedFilter.HIGH -> snapshot.items.filter { it.priority == NotificationPriority.HIGH }
            NotificationFeedFilter.NORMAL -> snapshot.items.filter { it.priority == NotificationPriority.NORMAL }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_notification_center_tab")
    ) {
        ElevateEnterpriseCard(contentPadding = PaddingValues(14.dp)) {
            ElevateSectionHeader(
                title = "Unified Notification Center",
                subtitle = "${snapshot.unreadCount} unread of ${snapshot.totalActiveCount} operational alert${if (snapshot.totalActiveCount == 1) "" else "s"}",
                badgeLabel = if (snapshot.urgentUnreadCount > 0) "${snapshot.urgentUnreadCount} Urgent" else if (snapshot.unreadCount > 0) "${snapshot.unreadCount} Unread" else "All Clear",
                badgeTone = when {
                    snapshot.urgentUnreadCount > 0 -> ElevateStatusTone.CRITICAL
                    snapshot.unreadCount > 0 -> ElevateStatusTone.WARNING
                    else -> ElevateStatusTone.SUCCESS
                }
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationFeedFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        NotificationFeedFilter.ALL -> snapshot.items.size
                        NotificationFeedFilter.UNREAD -> snapshot.items.count { !it.isRead }
                        NotificationFeedFilter.URGENT -> snapshot.items.count { it.priority == NotificationPriority.URGENT }
                        NotificationFeedFilter.HIGH -> snapshot.items.count { it.priority == NotificationPriority.HIGH }
                        NotificationFeedFilter.NORMAL -> snapshot.items.count { it.priority == NotificationPriority.NORMAL }
                    }
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = {
                            Text(
                                text = "${filter.label} ($count)",
                                fontSize = 11.5.sp,
                                fontWeight = if (activeFilter == filter) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("notif_filter_${filter.name.lowercase(Locale.US)}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onMarkAllRead(snapshot.items.map { it.id }) },
                    enabled = snapshot.unreadCount > 0,
                    shape = RoundedCornerShape(ElevateTokens.TileRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_mark_all_read_btn")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mark All Read", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showPreferences = !showPreferences },
                    shape = RoundedCornerShape(ElevateTokens.TileRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_prefs_toggle_btn")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showPreferences) "Hide Prefs" else "Categories", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            AnimatedVisibility(visible = showPreferences) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("notif_category_prefs_panel")
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Per-Category Alert Preferences",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        TextButton(
                            onClick = onResetReadMarks,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Reset Read", fontSize = 11.5.sp)
                        }
                    }
                    NotificationCategory.entries.forEach { cat ->
                        val enabled = snapshot.categoryPreferences[cat] != false
                        Surface(
                            shape = RoundedCornerShape(ElevateTokens.TileRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(cat.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    Text(cat.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { onToggleCategoryPreference(cat, it) },
                                    modifier = Modifier.testTag("notif_cat_switch_${cat.id.lowercase(Locale.US)}")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredItems.isEmpty()) {
            ElevateEmptyStateCard(
                icon = Icons.Default.CheckCircle,
                title = if (activeFilter == NotificationFeedFilter.ALL) "All Operations Sparkling Clear" else "No ${activeFilter.label} Alerts",
                message = "Overdue invoices, urgent repairs, low chemical alerts, QA exceptions, and sync notices appear here automatically.",
                modifier = Modifier.testTag("notif_empty_state")
            )
        } else {
            filteredItems.forEach { item ->
                val tone = when (item.priority) {
                    NotificationPriority.URGENT -> ElevateStatusTone.CRITICAL
                    NotificationPriority.HIGH -> ElevateStatusTone.WARNING
                    NotificationPriority.NORMAL -> ElevateStatusTone.INFO
                }
                val toneColors = notifToneColors(tone)
                val icon = when (item.category) {
                    NotificationCategory.OVERDUE_INVOICE -> Icons.Default.Paid
                    NotificationCategory.REPAIR_DISPATCH -> Icons.Default.Build
                    NotificationCategory.LOW_CHEMICAL -> Icons.Default.Science
                    NotificationCategory.SERVICE_QA -> Icons.Default.FactCheck
                    NotificationCategory.AUTOMATION -> Icons.Default.Settings
                    NotificationCategory.SYNC_AND_ROUTE -> Icons.Default.CloudSync
                }
                Surface(
                    shape = RoundedCornerShape(ElevateTokens.CardRadius),
                    color = if (item.isRead) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (item.isRead) 0.8.dp else 1.25.dp,
                        color = if (item.isRead) {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        } else {
                            toneColors.accent.copy(alpha = 0.55f)
                        }
                    ),
                    tonalElevation = if (item.isRead) 0.dp else 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notif_item_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(toneColors.container)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = item.category.label,
                                    tint = toneColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!item.isRead) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(toneColors.accent)
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (item.isRead) FontWeight.SemiBold else FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.category.label} • ${dateFmt.format(Date(item.timestampMillis))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ElevateStatusBadge(label = item.priority.label, tone = tone)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onMarkRead(item.id, !item.isRead) },
                                modifier = Modifier.testTag("notif_toggle_read_${item.id}")
                            ) {
                                Icon(
                                    imageVector = if (item.isRead) Icons.Default.MarkEmailUnread else Icons.Default.MarkEmailRead,
                                    contentDescription = if (item.isRead) "Mark as Unread" else "Mark as Read",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = {
                                    if (!item.isRead) onMarkRead(item.id, true)
                                    onTriggerItemAction(item)
                                },
                                shape = RoundedCornerShape(ElevateTokens.TileRadius),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("notif_action_${item.id}")
                            ) {
                                Text(item.actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
