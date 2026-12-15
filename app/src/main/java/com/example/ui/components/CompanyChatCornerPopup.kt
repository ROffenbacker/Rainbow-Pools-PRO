package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatChannel
import com.example.data.model.ChatMessage
import com.example.data.model.Technician
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Compact floating Company Chat pop-up anchored in the bottom-start corner so every technician
 * across the organization can chime into company channels, spin up group side-chats, or start
 * private 1:1 direct messages without leaving their current screen.
 */
@Composable
fun CompanyChatCornerPopup(
    currentTech: Technician,
    hasAdminAccess: Boolean,
    allTechnicians: List<Technician>,
    channels: List<ChatChannel>,
    messages: List<ChatMessage>,
    readTimestamps: Map<String, Long>,
    activeChannelId: String,
    onSelectChannel: (String) -> Unit,
    onMarkRead: (String) -> Unit,
    onSendMessage: (channelId: String, text: String, replyTo: ChatMessage?) -> Unit,
    onCreateSideChat: (name: String, members: List<Technician>, topic: String) -> Unit,
    onOpenDirectChat: (Technician) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit,
    onDeleteChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var showCreatePanel by remember { mutableStateOf(false) }
    var createModeIsGroup by remember { mutableStateOf(false) }
    var newChatName by remember { mutableStateOf("") }
    var newChatTopic by remember { mutableStateOf("") }
    var selectedMemberIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var draftMessage by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var activeActionMessageId by remember { mutableStateOf<String?>(null) }

    val visibleChannels = remember(channels, currentTech.id, hasAdminAccess) {
        channels.filter { it.isVisibleTo(currentTech.id, hasAdminAccess) }
    }
    val activeChannel = remember(visibleChannels, activeChannelId) {
        visibleChannels.firstOrNull { it.id == activeChannelId }
            ?: visibleChannels.firstOrNull()
    }
    val channelMessages = remember(messages, activeChannel?.id) {
        val cid = activeChannel?.id ?: return@remember emptyList()
        messages.filter { it.channelId == cid }.sortedBy { it.timestampMillis }
    }

    val unreadByChannel = remember(messages, readTimestamps, currentTech.id, visibleChannels) {
        val techKeyPrefix = "${currentTech.id.trim().lowercase()}::"
        visibleChannels.associate { ch ->
            val lastRead = readTimestamps["$techKeyPrefix${ch.id}"] ?: 0L
            val count = messages.count { msg ->
                msg.channelId == ch.id &&
                    msg.timestampMillis > lastRead &&
                    !msg.senderId.equals(currentTech.id, ignoreCase = true)
            }
            ch.id to count
        }
    }
    val totalUnread = remember(unreadByChannel) { unreadByChannel.values.sum() }

    val listState = rememberLazyListState()
    LaunchedEffect(isExpanded, activeChannel?.id, channelMessages.size) {
        if (isExpanded && activeChannel != null) {
            onMarkRead(activeChannel.id)
            if (channelMessages.isNotEmpty()) {
                listState.animateScrollToItem(channelMessages.lastIndex)
            }
        }
    }

    val activeTeammates = remember(allTechnicians, currentTech.id) {
        allTechnicians.filter { it.isActive && !it.id.equals(currentTech.id, ignoreCase = true) }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start
    ) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .widthIn(min = 290.dp, max = 336.dp)
                    .heightIn(max = 435.dp)
                    .padding(bottom = 8.dp)
                    .testTag("company_chat_popup_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact Ocean Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when (activeChannel?.channelType) {
                                        ChatChannel.TYPE_DIRECT -> Icons.Default.Person
                                        ChatChannel.TYPE_SIDE_CHAT -> Icons.Default.Group
                                        else -> Icons.Default.Forum
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (showCreatePanel) "New Side-Chat"
                                        else activeChannel?.name ?: "# All Techs",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = when {
                                        showCreatePanel -> "1:1 DM or group side-chat"
                                        activeChannel?.channelType == ChatChannel.TYPE_PUBLIC ->
                                            "${allTechnicians.count { it.isActive }} techs • Company Chat"
                                        activeChannel != null ->
                                            activeChannel.memberNames.joinToString(", ").ifBlank { activeChannel.topic }
                                        else -> "Team Chat"
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!showCreatePanel &&
                                    activeChannel != null &&
                                    activeChannel.id != ChatChannel.DEFAULT_ALL_HANDS_ID &&
                                    activeChannel.id != ChatChannel.DEFAULT_DISPATCH_ID &&
                                    activeChannel.id != ChatChannel.DEFAULT_REPAIRS_ID &&
                                    (hasAdminAccess || activeChannel.createdById.equals(currentTech.id, ignoreCase = true))
                                ) {
                                    IconButton(
                                        onClick = { onDeleteChannel(activeChannel.id) },
                                        modifier = Modifier
                                            .size(30.dp)
                                            .testTag("chat_delete_channel_btn")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete Side-Chat",
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showCreatePanel = !showCreatePanel },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .testTag("chat_new_sidechat_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showCreatePanel) Icons.Default.Close else Icons.Default.AddComment,
                                        contentDescription = if (showCreatePanel) "Back to chat" else "New Side-Chat or DM",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { isExpanded = false },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .testTag("chat_minimize_btn")
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Minimize Company Chat",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Horizontal Compact Channel & Side-Chat Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        visibleChannels.forEach { ch ->
                            val isSelected = !showCreatePanel && ch.id == activeChannel?.id
                            val unread = unreadByChannel[ch.id] ?: 0
                            Surface(
                                onClick = {
                                    showCreatePanel = false
                                    replyTarget = null
                                    onSelectChannel(ch.id)
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.testTag("chat_channel_chip_${ch.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    val prefix = when (ch.channelType) {
                                        ChatChannel.TYPE_DIRECT -> "@"
                                        ChatChannel.TYPE_SIDE_CHAT -> "⚡"
                                        else -> ""
                                    }
                                    Text(
                                        text = "$prefix${ch.name}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        fontWeight = if (isSelected || unread > 0) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (unread > 0 && !isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFEF4444)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (unread > 9) "9+" else unread.toString(),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = { showCreatePanel = true },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.testTag("chat_strip_add_sidechat")
                        ) {
                            Text(
                                text = "+ Side-Chat",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    if (showCreatePanel) {
                        // Inline Create 1:1 DM or Group Side-Chat Panel
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(min = 120.dp, max = 300.dp)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = { createModeIsGroup = false },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (!createModeIsGroup) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "1:1 Direct",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!createModeIsGroup) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                    )
                                }
                                Surface(
                                    onClick = { createModeIsGroup = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (createModeIsGroup) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Group Side-Chat",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (createModeIsGroup) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                    )
                                }
                            }

                            if (!createModeIsGroup) {
                                Text(
                                    text = "Tap a teammate to open a private side-chat:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (activeTeammates.isEmpty()) {
                                        item {
                                            Text(
                                                text = "Add more technicians in Admin -> Techs to start 1:1 DMs.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        items(activeTeammates, key = { it.id }) { mate ->
                                            Surface(
                                                onClick = {
                                                    onOpenDirectChat(mate)
                                                    showCreatePanel = false
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("chat_dm_tech_${mate.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = mate.name,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = mate.truckNumber.ifBlank { "Field Tech" },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = "Chat →",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = newChatName,
                                    onValueChange = { if (it.length <= 50) newChatName = it },
                                    label = { Text("Side-chat name", fontSize = 12.sp) },
                                    placeholder = { Text("e.g., North Route Crew", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_sidechat_name_input")
                                )
                                Text(
                                    text = "Include teammates (${selectedMemberIds.size} selected):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(activeTeammates, key = { it.id }) { mate ->
                                        val checked = mate.id in selectedMemberIds
                                        Surface(
                                            onClick = {
                                                selectedMemberIds = if (checked) {
                                                    selectedMemberIds - mate.id
                                                } else {
                                                    selectedMemberIds + mate.id
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${mate.name} (${mate.truckNumber.ifBlank { "Tech" }})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (checked) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        val chosen = activeTeammates.filter { it.id in selectedMemberIds }
                                        val finalName = newChatName.trim().ifBlank {
                                            chosen.joinToString(", ") { it.name.substringBefore(" ") }
                                                .ifBlank { "Crew Side-Chat" }
                                        }
                                        onCreateSideChat(finalName, chosen, newChatTopic.trim())
                                        newChatName = ""
                                        newChatTopic = ""
                                        selectedMemberIds = emptySet()
                                        showCreatePanel = false
                                    },
                                    enabled = newChatName.isNotBlank() || selectedMemberIds.isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .testTag("chat_create_sidechat_submit")
                                ) {
                                    Text("Create Side-Chat", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        // Message Feed
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(min = 165.dp, max = 245.dp)
                        ) {
                            if (channelMessages.isEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp, horizontal = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            Icons.Default.Forum,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "No messages in ${activeChannel?.name ?: "this chat"} yet",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Chime in below so the crew sees it live.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                items(channelMessages, key = { it.id }) { msg ->
                                    val isMe = msg.senderId.equals(currentTech.id, ignoreCase = true)
                                    val showActions = activeActionMessageId == msg.id
                                    ChatMessageBubble(
                                        message = msg,
                                        isMe = isMe,
                                        showQuickBar = showActions,
                                        onToggleQuickBar = {
                                            activeActionMessageId = if (showActions) null else msg.id
                                        },
                                        onReply = {
                                            replyTarget = msg
                                            activeActionMessageId = null
                                        },
                                        onReact = { emoji ->
                                            onToggleReaction(msg.id, emoji)
                                            activeActionMessageId = null
                                        }
                                    )
                                }
                            }
                        }

                        // Quick 1-Tap Field Replies (when draft is empty)
                        if (draftMessage.isBlank() && replyTarget == null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("On my way 🚐", "Got it covered 👍", "Need extra chlorine", "Gate unlocked ✅").forEach { quick ->
                                    Surface(
                                        onClick = {
                                            activeChannel?.let { ch ->
                                                onSendMessage(ch.id, quick, null)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    ) {
                                        Text(
                                            text = quick,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Reply-To Quote Banner
                        replyTarget?.let { rt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Replying to ${rt.senderName}: ${rt.text.take(40)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { replyTarget = null },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel reply", modifier = Modifier.size(13.dp))
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Compact Message Input Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = draftMessage,
                                onValueChange = { if (it.length <= 1000) draftMessage = it },
                                placeholder = {
                                    Text(
                                        text = "Message ${activeChannel?.name ?: "team"}...",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val ch = activeChannel
                                        if (ch != null && draftMessage.isNotBlank()) {
                                            onSendMessage(ch.id, draftMessage, replyTarget)
                                            draftMessage = ""
                                            replyTarget = null
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )
                            Surface(
                                onClick = {
                                    val ch = activeChannel
                                    if (ch != null && draftMessage.isNotBlank()) {
                                        onSendMessage(ch.id, draftMessage, replyTarget)
                                        draftMessage = ""
                                        replyTarget = null
                                    }
                                },
                                enabled = draftMessage.isNotBlank() && activeChannel != null,
                                shape = CircleShape,
                                color = if (draftMessage.isNotBlank()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("chat_send_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send Chat Message",
                                        tint = if (draftMessage.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Very Small Floating Launcher Pill
        Surface(
            onClick = { isExpanded = !isExpanded },
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            color = Color.Transparent,
            modifier = Modifier
                .height(42.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF0284C7),
                            Color(0xFF0D9488)
                        )
                    )
                )
                .testTag("company_chat_launcher_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Forum,
                    contentDescription = "Company Team Chat",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (isExpanded) "Hide Chat" else "Team Chat",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
                if (totalUnread > 0 && !isExpanded) {
                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (totalUnread > 9) "9+" else totalUnread.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isMe: Boolean,
    showQuickBar: Boolean,
    onToggleQuickBar: () -> Unit,
    onReply: () -> Unit,
    onReact: (String) -> Unit
) {
    val timeLabel = remember(message.timestampMillis) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.timestampMillis))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (!isMe) {
                val initials = remember(message.senderName) {
                    message.senderName.trim().split(Regex("\\s+"))
                        .mapNotNull { it.firstOrNull()?.uppercase() }
                        .take(2)
                        .joinToString("")
                        .ifBlank { "T" }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = 14.dp,
                    topEnd = 14.dp,
                    bottomStart = if (isMe) 14.dp else 4.dp,
                    bottomEnd = if (isMe) 4.dp else 14.dp
                ),
                color = if (isMe) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                },
                modifier = Modifier
                    .widthIn(max = 248.dp)
                    .clickable(onClick = onToggleQuickBar)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (isMe) "You" else message.senderName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                        if (message.senderTruck.isNotBlank() && !isMe) {
                            Text(
                                text = "• ${message.senderTruck}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }

                    if (message.replyToPreview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp, bottom = 3.dp)
                        ) {
                            Text(
                                text = "↩ ${message.replyToSender}: ${message.replyToPreview}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                        color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )

                    if (message.reactions.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            message.reactions.forEach { (emoji, users) ->
                                if (users.isNotEmpty()) {
                                    Surface(
                                        onClick = { onReact(emoji) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = "$emoji ${users.size}",
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = showQuickBar) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 3.dp)
            ) {
                ChatMessage.QUICK_REACTIONS.forEach { emoji ->
                    Surface(
                        onClick = { onReact(emoji) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 12.sp)
                        }
                    }
                }
                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "Reply", modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Reply", fontSize = 10.5.sp)
                }
            }
        }
    }
}
