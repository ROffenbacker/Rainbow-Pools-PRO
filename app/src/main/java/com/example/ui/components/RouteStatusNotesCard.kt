package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RouteStatusNote
import com.example.data.model.RouteStatusNoteJsonCodec
import com.example.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RouteStatusNotesCard(
    selectedDay: String,
    notes: List<RouteStatusNote>,
    isAdminView: Boolean,
    onPostNote: (statusTag: String, message: String) -> Unit,
    onToggleResolved: ((String) -> Unit)? = null,
    onDeleteNote: ((String) -> Unit)? = null,
    defaultExpandedList: Boolean = isAdminView,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val dayNotes = remember(notes, selectedDay) {
        notes.filter {
            it.dayOfWeek.trim().equals(selectedDay.trim(), ignoreCase = true) ||
                it.dayOfWeek.trim().startsWith(selectedDay.trim().take(3), ignoreCase = true)
        }.sortedByDescending { it.createdAtMillis }
    }
    val activeCount = remember(dayNotes) { dayNotes.count { !it.isResolved } }
    var draftNote by remember(selectedDay) { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("Update") }
    var listExpanded by remember(selectedDay, defaultExpandedList) { mutableStateOf(defaultExpandedList) }
    var showTagRow by remember { mutableStateOf(isAdminView) }
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    fun submitDraft() {
        val cleaned = draftNote.trim()
        if (cleaned.isEmpty()) return
        onPostNote(selectedTag, cleaned)
        draftNote = ""
        listExpanded = true
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (activeCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
        ),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isAdminView) "admin_route_notes_card" else "route_map_notes_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAdminView) "$selectedDay Field Route Notes & Status" else "$selectedDay Route Notes & Status",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Synced to Admin Portal",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (activeCount > 0) "$activeCount Synced" else "Admin Sync",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (dayNotes.isNotEmpty() || !isAdminView) {
                        IconButton(
                            onClick = {
                                listExpanded = !listExpanded
                                if (listExpanded) showTagRow = true
                            },
                            modifier = Modifier
                                .testTag(if (isAdminView) "admin_route_notes_toggle" else "route_map_notes_toggle")
                        ) {
                            Icon(
                                imageVector = if (listExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (listExpanded) "Hide route notes" else "Show route notes",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Text Input + Send button (always visible in Route Map section)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = {
                        draftNote = it.take(600)
                        if (it.isNotEmpty() && !showTagRow) showTagRow = true
                    },
                    placeholder = {
                        Text(
                            text = if (isAdminView) {
                                "Post a dispatch note to field techs for $selectedDay..."
                            } else {
                                "Route-wide note or status update (syncs to Admin)..."
                            },
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(if (isAdminView) "admin_route_note_input" else "route_map_note_input")
                )

                FilledIconButton(
                    onClick = { submitDraft() },
                    enabled = draftNote.trim().isNotEmpty(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(if (isAdminView) "admin_route_note_send_btn" else "route_map_note_send_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Post Route Status Update",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Quick Status Tag Chips
            AnimatedVisibility(visible = showTagRow || draftNote.isNotEmpty() || listExpanded) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(RouteStatusNoteJsonCodec.DEFAULT_STATUS_TAGS) { tag ->
                        val isSel = selectedTag == tag
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedTag = tag },
                            label = {
                                Text(
                                    text = tag,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("route_note_tag_$tag")
                        )
                    }
                }
            }

            // Synced Notes Feed for Selected Day
            AnimatedVisibility(visible = listExpanded || (isAdminView && dayNotes.isNotEmpty())) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (dayNotes.isEmpty()) {
                        Text(
                            text = "No route-wide notes posted for $selectedDay yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    } else {
                        val visibleNotes = if (isAdminView) dayNotes else dayNotes.take(4)
                        visibleNotes.forEach { note ->
                            val tagBg = when (note.statusTag.lowercase(Locale.US)) {
                                "on track" -> if (isDark) Color(0xFF0E2F1E) else Color(0xFFDCFCE7)
                                "delay", "weather", "access issue" -> if (isDark) Color(0xFF3A2A0A) else Color(0xFFFEF3C7)
                                "low stock" -> if (isDark) Color(0xFF3F1316) else Color(0xFFFEE2E2)
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                            val tagFg = when (note.statusTag.lowercase(Locale.US)) {
                                "on track" -> if (isDark) Color(0xFF4ADE80) else Color(0xFF166534)
                                "delay", "weather", "access issue" -> if (isDark) Color(0xFFFBBF24) else Color(0xFF92400E)
                                "low stock" -> if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (note.isResolved) 0.35f else 0.65f
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("route_note_item_${note.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = tagBg
                                            ) {
                                                Text(
                                                    text = note.statusTag,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tagFg,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = note.technicianName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "• ${timeFormatter.format(Date(note.createdAtMillis))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = note.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (note.isResolved) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            textDecoration = if (note.isResolved) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                    }

                                    if (onToggleResolved != null) {
                                        IconButton(
                                            onClick = { onToggleResolved(note.id) }
                                        ) {
                                            Icon(
                                                imageVector = if (note.isResolved) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = if (note.isResolved) "Reopen route note" else "Mark route note resolved",
                                                tint = if (note.isResolved) {
                                                    if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (onDeleteNote != null) {
                                        IconButton(
                                            onClick = { onDeleteNote(note.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete route note",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
