package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ChatChannel
import com.example.data.model.ChatMessage
import com.example.data.model.Technician
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real-time organization chat repository supporting:
 * - Instant offline-first local persistence in SharedPreferences JSON
 * - Live bidirectional sync with Firebase Firestore (/users/{uid}/chat_* and /tenants/{tenantId}/chat_*)
 * - Shared access by Android UI and LocalWebAdminServer LAN endpoints so phone techs & web portal chat live.
 */
class CompanyChatRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val db: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.onFailure {
            Log.w(TAG, "Firestore instance unavailable for company chat: ${it.message}")
        }.getOrNull()
    }

    private val _channels = MutableStateFlow<List<ChatChannel>>(emptyList())
    val channels: StateFlow<List<ChatChannel>> = _channels.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    // Map of "techId::channelId" -> lastReadTimestampMillis
    private val _readTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val readTimestamps: StateFlow<Map<String, Long>> = _readTimestamps.asStateFlow()

    private var activeUserId: String? = null
    private var activeTenantId: String? = null
    private var channelsListener: ListenerRegistration? = null
    private var messagesListener: ListenerRegistration? = null
    private var tenantChannelsListener: ListenerRegistration? = null
    private var tenantMessagesListener: ListenerRegistration? = null

    private val lock = Any()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            val loadedChannels = mutableListOf<ChatChannel>()
            val rawCh = prefs.getString(KEY_CHANNELS, null)
            if (!rawCh.isNullOrBlank()) {
                runCatching {
                    val arr = JSONArray(rawCh)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { ChatChannel.fromJson(it) }?.let { loadedChannels.add(it) }
                    }
                }
            }
            // Ensure default org channels always exist
            val existingIds = loadedChannels.map { it.id }.toSet()
            ChatChannel.defaultChannels().forEach { def ->
                if (def.id !in existingIds) loadedChannels.add(def)
            }

            val loadedMessages = mutableListOf<ChatMessage>()
            val rawMsg = prefs.getString(KEY_MESSAGES, null)
            if (!rawMsg.isNullOrBlank()) {
                runCatching {
                    val arr = JSONArray(rawMsg)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { ChatMessage.fromJson(it) }?.let { loadedMessages.add(it) }
                    }
                }
            }

            val loadedReads = mutableMapOf<String, Long>()
            val rawReads = prefs.getString(KEY_READ_TS, null)
            if (!rawReads.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(rawReads)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        loadedReads[k] = obj.optLong(k, 0L)
                    }
                }
            }

            _channels.value = sortChannels(loadedChannels)
            _messages.value = loadedMessages.sortedBy { it.timestampMillis }.takeLast(MAX_LOCAL_MESSAGES)
            _readTimestamps.value = loadedReads
            persistToDiskLocked()
        }
    }

    private fun persistToDiskLocked() {
        val chArr = JSONArray()
        _channels.value.forEach { chArr.put(it.toJson()) }
        val msgArr = JSONArray()
        _messages.value.takeLast(MAX_LOCAL_MESSAGES).forEach { msgArr.put(it.toJson()) }
        val readObj = JSONObject()
        _readTimestamps.value.forEach { (k, v) -> readObj.put(k, v) }

        prefs.edit()
            .putString(KEY_CHANNELS, chArr.toString())
            .putString(KEY_MESSAGES, msgArr.toString())
            .putString(KEY_READ_TS, readObj.toString())
            .apply()
    }

    private fun sortChannels(list: List<ChatChannel>): List<ChatChannel> {
        val pinnedOrder = mapOf(
            ChatChannel.DEFAULT_ALL_HANDS_ID to 0,
            ChatChannel.DEFAULT_DISPATCH_ID to 1,
            ChatChannel.DEFAULT_REPAIRS_ID to 2
        )
        return list.distinctBy { it.id }.sortedWith(
            compareBy<ChatChannel> { pinnedOrder[it.id] ?: 10 }
                .thenByDescending { it.lastMessageAt }
                .thenBy { it.name.lowercase() }
        )
    }

    /**
     * Attaches real-time Firestore snapshot listeners when an authenticated user is active.
     */
    fun startCloudSync(userId: String?, tenantId: String? = null) {
        val cleanUid = userId?.trim()?.takeIf { it.isNotBlank() }
        val cleanTenant = tenantId?.trim()?.takeIf { it.isNotBlank() }
        if (cleanUid == activeUserId && cleanTenant == activeTenantId) return

        stopCloudSync()
        activeUserId = cleanUid
        activeTenantId = cleanTenant
        if (cleanUid == null) return

        val firestore = db ?: return
        val userRef = firestore.collection("users").document(cleanUid)

        channelsListener = userRef.collection("chat_channels")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "users/$cleanUid/chat_channels")
                    return@addSnapshotListener
                }
                val remote = snap?.documents?.mapNotNull { doc ->
                    ChatChannel.fromFirestoreMap(doc.id, doc.data.orEmpty())
                }.orEmpty()
                if (remote.isNotEmpty()) mergeRemoteChannels(remote)
            }

        messagesListener = userRef.collection("chat_messages")
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(250)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "users/$cleanUid/chat_messages")
                    return@addSnapshotListener
                }
                val remote = snap?.documents?.mapNotNull { doc ->
                    ChatMessage.fromFirestoreMap(doc.id, doc.data.orEmpty())
                }.orEmpty()
                if (remote.isNotEmpty()) mergeRemoteMessages(remote)
            }

        if (cleanTenant != null) {
            val tenantRef = firestore.collection("tenants").document(cleanTenant)
            tenantChannelsListener = tenantRef.collection("chat_channels")
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    val remote = snap?.documents?.mapNotNull { doc ->
                        ChatChannel.fromFirestoreMap(doc.id, doc.data.orEmpty())
                    }.orEmpty()
                    if (remote.isNotEmpty()) mergeRemoteChannels(remote)
                }
            tenantMessagesListener = tenantRef.collection("chat_messages")
                .orderBy("timestampMillis", Query.Direction.DESCENDING)
                .limit(250)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    val remote = snap?.documents?.mapNotNull { doc ->
                        ChatMessage.fromFirestoreMap(doc.id, doc.data.orEmpty())
                    }.orEmpty()
                    if (remote.isNotEmpty()) mergeRemoteMessages(remote)
                }
        }
    }

    fun stopCloudSync() {
        channelsListener?.remove()
        messagesListener?.remove()
        tenantChannelsListener?.remove()
        tenantMessagesListener?.remove()
        channelsListener = null
        messagesListener = null
        tenantChannelsListener = null
        tenantMessagesListener = null
        activeUserId = null
        activeTenantId = null
    }

    private fun mergeRemoteChannels(remote: List<ChatChannel>) {
        synchronized(lock) {
            val byId = _channels.value.associateBy { it.id }.toMutableMap()
            remote.forEach { r ->
                val cur = byId[r.id]
                if (cur == null || r.lastMessageAt >= cur.lastMessageAt) {
                    byId[r.id] = r
                }
            }
            _channels.value = sortChannels(byId.values.toList())
            persistToDiskLocked()
        }
    }

    private fun mergeRemoteMessages(remote: List<ChatMessage>) {
        synchronized(lock) {
            val byId = _messages.value.associateBy { it.id }.toMutableMap()
            remote.forEach { r -> byId[r.id] = r }
            _messages.value = byId.values.sortedBy { it.timestampMillis }.takeLast(MAX_LOCAL_MESSAGES)
            persistToDiskLocked()
        }
    }

    fun createSideChat(
        name: String,
        memberTechs: List<Technician>,
        creator: Technician,
        topic: String = "",
        channelType: String = ChatChannel.TYPE_SIDE_CHAT
    ): ChatChannel {
        val cleanName = name.trim().take(80).ifBlank { "Side Chat" }
        val allMembers = (memberTechs + creator).distinctBy { it.id }
        val now = System.currentTimeMillis()
        val channelId = if (channelType == ChatChannel.TYPE_DIRECT && allMembers.size == 2) {
            ChatChannel.directChannelId(allMembers[0].id, allMembers[1].id)
        } else {
            "ch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }

        // Reuse existing 1:1 DM if already created
        if (channelType == ChatChannel.TYPE_DIRECT) {
            val existing = _channels.value.firstOrNull { it.id == channelId }
            if (existing != null) return existing
        }

        val channel = ChatChannel(
            id = channelId,
            name = cleanName,
            channelType = channelType,
            topic = topic.trim().take(200),
            createdById = creator.id.ifBlank { "tech" },
            createdByName = creator.name.ifBlank { "Technician" },
            memberIds = allMembers.map { it.id }.take(50),
            memberNames = allMembers.map { it.name }.take(50),
            lastMessagePreview = "",
            lastMessageSender = "",
            lastMessageAt = now,
            createdAtMillis = now
        )

        synchronized(lock) {
            _channels.value = sortChannels(_channels.value.filterNot { it.id == channel.id } + channel)
            persistToDiskLocked()
        }
        pushChannelToCloud(channel)
        return channel
    }

    fun createCustomChannelFromRaw(
        name: String,
        channelType: String,
        topic: String,
        createdById: String,
        createdByName: String,
        memberIds: List<String>,
        memberNames: List<String>
    ): ChatChannel {
        val safeType = channelType.uppercase().let {
            if (it in setOf(ChatChannel.TYPE_PUBLIC, ChatChannel.TYPE_SIDE_CHAT, ChatChannel.TYPE_DIRECT)) it
            else ChatChannel.TYPE_SIDE_CHAT
        }
        val cleanName = name.trim().take(80).ifBlank { "Side Chat" }
        val now = System.currentTimeMillis()
        val channelId = if (safeType == ChatChannel.TYPE_DIRECT && memberIds.size == 2) {
            ChatChannel.directChannelId(memberIds[0], memberIds[1])
        } else {
            "ch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }
        if (safeType == ChatChannel.TYPE_DIRECT) {
            val existing = _channels.value.firstOrNull { it.id == channelId }
            if (existing != null) return existing
        }
        val channel = ChatChannel(
            id = channelId,
            name = cleanName,
            channelType = safeType,
            topic = topic.trim().take(200),
            createdById = createdById.ifBlank { "office_web" }.take(128),
            createdByName = createdByName.ifBlank { "Office" }.take(120),
            memberIds = memberIds.distinct().take(50),
            memberNames = memberNames.distinct().take(50),
            lastMessagePreview = "",
            lastMessageSender = "",
            lastMessageAt = now,
            createdAtMillis = now
        )
        synchronized(lock) {
            _channels.value = sortChannels(_channels.value.filterNot { it.id == channel.id } + channel)
            persistToDiskLocked()
        }
        pushChannelToCloud(channel)
        return channel
    }

    fun openOrCreateDirectChat(currentTech: Technician, otherTech: Technician): ChatChannel {
        val dmId = ChatChannel.directChannelId(currentTech.id, otherTech.id)
        val existing = _channels.value.firstOrNull { it.id == dmId }
        if (existing != null) return existing
        val firstA = currentTech.name.trim().split(" ").firstOrNull().orEmpty().ifBlank { currentTech.name }
        val firstB = otherTech.name.trim().split(" ").firstOrNull().orEmpty().ifBlank { otherTech.name }
        return createSideChat(
            name = "$firstA & $firstB",
            memberTechs = listOf(otherTech),
            creator = currentTech,
            topic = "Direct chat",
            channelType = ChatChannel.TYPE_DIRECT
        )
    }

    fun sendMessage(
        channelId: String,
        senderId: String,
        senderName: String,
        senderTruck: String,
        text: String,
        replyToMessageId: String = "",
        replyToSender: String = "",
        replyToPreview: String = ""
    ): ChatMessage? {
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty() || channelId.isBlank()) return null

        val now = System.currentTimeMillis()
        val msg = ChatMessage(
            id = "msg_${now}_${UUID.randomUUID().toString().replace("-", "").take(6)}",
            channelId = channelId.trim(),
            senderId = senderId.ifBlank { "tech" }.take(128),
            senderName = senderName.ifBlank { "Technician" }.take(120),
            senderTruck = senderTruck.take(60),
            text = cleanText,
            replyToMessageId = replyToMessageId.take(128),
            replyToSender = replyToSender.take(120),
            replyToPreview = replyToPreview.take(200),
            reactions = emptyMap(),
            timestampMillis = now
        )

        var updatedChannel: ChatChannel? = null
        synchronized(lock) {
            _messages.value = (_messages.value + msg).sortedBy { it.timestampMillis }.takeLast(MAX_LOCAL_MESSAGES)
            val updatedList = _channels.value.map { ch ->
                if (ch.id == msg.channelId) {
                    val next = ch.copy(
                        lastMessagePreview = cleanText.take(120),
                        lastMessageSender = msg.senderName,
                        lastMessageAt = now
                    )
                    updatedChannel = next
                    next
                } else {
                    ch
                }
            }
            _channels.value = sortChannels(updatedList)
            val key = readKey(senderId, msg.channelId)
            _readTimestamps.value = _readTimestamps.value + (key to now)
            persistToDiskLocked()
        }

        pushMessageToCloud(msg)
        updatedChannel?.let { pushChannelToCloud(it) }
        return msg
    }

    fun toggleReaction(messageId: String, emoji: String, reactorName: String): ChatMessage? {
        val cleanEmoji = emoji.trim().take(12)
        val cleanName = reactorName.trim().take(80)
        if (messageId.isBlank() || cleanEmoji.isEmpty() || cleanName.isEmpty()) return null

        var updatedMsg: ChatMessage? = null
        synchronized(lock) {
            val nextList = _messages.value.map { msg ->
                if (msg.id == messageId) {
                    val nextReactions = msg.reactions.toMutableMap()
                    val existing = nextReactions[cleanEmoji].orEmpty().toMutableList()
                    if (existing.any { it.equals(cleanName, ignoreCase = true) }) {
                        existing.removeAll { it.equals(cleanName, ignoreCase = true) }
                    } else {
                        existing.add(cleanName)
                    }
                    if (existing.isEmpty()) nextReactions.remove(cleanEmoji)
                    else nextReactions[cleanEmoji] = existing
                    val next = msg.copy(reactions = nextReactions)
                    updatedMsg = next
                    next
                } else {
                    msg
                }
            }
            _messages.value = nextList
            persistToDiskLocked()
        }

        updatedMsg?.let { pushMessageReactionToCloud(it) }
        return updatedMsg
    }

    fun deleteChannel(channelId: String): Boolean {
        if (channelId == ChatChannel.DEFAULT_ALL_HANDS_ID) return false
        synchronized(lock) {
            val before = _channels.value.size
            _channels.value = _channels.value.filterNot { it.id == channelId }
            _messages.value = _messages.value.filterNot { it.channelId == channelId }
            if (_channels.value.size == before) return false
            persistToDiskLocked()
        }
        deleteChannelFromCloud(channelId)
        return true
    }

    fun markChannelRead(techId: String, channelId: String) {
        if (techId.isBlank() || channelId.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val key = readKey(techId, channelId)
            _readTimestamps.value = _readTimestamps.value + (key to now)
            persistToDiskLocked()
        }
    }

    fun unreadCountFor(channelId: String, techId: String): Int {
        val lastRead = _readTimestamps.value[readKey(techId, channelId)] ?: 0L
        return _messages.value.count { msg ->
            msg.channelId == channelId &&
                msg.timestampMillis > lastRead &&
                !msg.senderId.equals(techId, ignoreCase = true)
        }
    }

    fun totalUnreadCount(techId: String, isAdmin: Boolean): Int {
        val visibleIds = _channels.value
            .filter { it.isVisibleTo(techId, isAdmin) }
            .map { it.id }
            .toSet()
        return visibleIds.sumOf { unreadCountFor(it, techId) }
    }

    private fun readKey(techId: String, channelId: String): String =
        "${techId.trim().lowercase()}::${channelId.trim()}"

    private fun pushChannelToCloud(channel: ChatChannel) {
        val uid = activeUserId ?: return
        val firestore = db ?: return
        val tid = activeTenantId
        scope.launch {
            try {
                firestore.collection("users").document(uid)
                    .collection("chat_channels").document(channel.id)
                    .set(channel.toFirestoreMap(userId = uid, tenantId = tid))
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$uid/chat_channels/${channel.id}")
            }
            if (!tid.isNullOrBlank()) {
                try {
                    firestore.collection("tenants").document(tid)
                        .collection("chat_channels").document(channel.id)
                        .set(channel.toFirestoreMap(tenantId = tid))
                        .await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort tenant mirror; user-scoped doc already succeeded.
                }
            }
        }
    }

    private fun pushMessageToCloud(msg: ChatMessage) {
        val uid = activeUserId ?: return
        val firestore = db ?: return
        val tid = activeTenantId
        scope.launch {
            try {
                firestore.collection("users").document(uid)
                    .collection("chat_messages").document(msg.id)
                    .set(msg.toFirestoreMap(userId = uid, tenantId = tid))
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$uid/chat_messages/${msg.id}")
            }
            if (!tid.isNullOrBlank()) {
                try {
                    firestore.collection("tenants").document(tid)
                        .collection("chat_messages").document(msg.id)
                        .set(msg.toFirestoreMap(tenantId = tid))
                        .await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort tenant mirror
                }
            }
        }
    }

    private fun pushMessageReactionToCloud(msg: ChatMessage) {
        val uid = activeUserId ?: return
        val firestore = db ?: return
        val tid = activeTenantId
        val patch = mapOf<String, Any>(
            "reactions" to msg.reactions.entries.take(16).associate { it.key to it.value.take(50) },
            "updatedAt" to FieldValue.serverTimestamp()
        )
        scope.launch {
            try {
                firestore.collection("users").document(uid)
                    .collection("chat_messages").document(msg.id)
                    .update(patch)
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "users/$uid/chat_messages/${msg.id}")
            }
            if (!tid.isNullOrBlank()) {
                try {
                    firestore.collection("tenants").document(tid)
                        .collection("chat_messages").document(msg.id)
                        .update(patch)
                        .await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort tenant mirror
                }
            }
        }
    }

    private fun deleteChannelFromCloud(channelId: String) {
        val uid = activeUserId ?: return
        val firestore = db ?: return
        val tid = activeTenantId
        scope.launch {
            try {
                firestore.collection("users").document(uid)
                    .collection("chat_channels").document(channelId)
                    .delete()
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "users/$uid/chat_channels/$channelId")
            }
            if (!tid.isNullOrBlank()) {
                try {
                    firestore.collection("tenants").document(tid)
                        .collection("chat_channels").document(channelId)
                        .delete()
                        .await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort tenant mirror
                }
            }
        }
    }

    companion object {
        private const val TAG = "CompanyChatRepository"
        private const val PREFS_NAME = "rainbow_company_chat_v1"
        private const val KEY_CHANNELS = "channels_json"
        private const val KEY_MESSAGES = "messages_json"
        private const val KEY_READ_TS = "read_timestamps_json"
        private const val MAX_LOCAL_MESSAGES = 400

        @Volatile
        private var INSTANCE: CompanyChatRepository? = null

        fun getInstance(context: Context): CompanyChatRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CompanyChatRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
