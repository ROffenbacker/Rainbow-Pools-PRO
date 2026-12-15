package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import org.json.JSONArray
import org.json.JSONObject

/**
 * Organization chat channel model supporting:
 * - PUBLIC: company-wide channels every tech can chime in on (# All Techs, # Dispatch & Routes, # Repairs & Parts)
 * - SIDE_CHAT: custom group side-chats created by techs for a subset of coworkers
 * - DIRECT: private 1:1 direct chats between two techs
 */
@Keep
@IgnoreExtraProperties
data class ChatChannel(
    val id: String = "",
    val name: String = "",
    val channelType: String = TYPE_PUBLIC,
    val topic: String = "",
    val createdById: String = "",
    val createdByName: String = "",
    val memberIds: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    val lastMessagePreview: String = "",
    val lastMessageSender: String = "",
    val lastMessageAt: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
) {
    companion object {
        const val TYPE_PUBLIC = "PUBLIC"
        const val TYPE_SIDE_CHAT = "SIDE_CHAT"
        const val TYPE_DIRECT = "DIRECT"

        const val DEFAULT_ALL_HANDS_ID = "ch_all_hands"
        const val DEFAULT_DISPATCH_ID = "ch_dispatch"
        const val DEFAULT_REPAIRS_ID = "ch_repairs"

        fun defaultChannels(): List<ChatChannel> {
            val baseTime = 1700000000000L
            return listOf(
                ChatChannel(
                    id = DEFAULT_ALL_HANDS_ID,
                    name = "# All Techs",
                    channelType = TYPE_PUBLIC,
                    topic = "Company-wide lounge for every tech & office",
                    createdById = "system",
                    createdByName = "Rainbow Pools",
                    memberIds = emptyList(),
                    memberNames = emptyList(),
                    lastMessagePreview = "Welcome to Company Chat! Chime in or start a side-chat anytime.",
                    lastMessageSender = "Rainbow Pools",
                    lastMessageAt = baseTime + 3000L,
                    createdAtMillis = baseTime + 1000L
                ),
                ChatChannel(
                    id = DEFAULT_DISPATCH_ID,
                    name = "# Dispatch & Routes",
                    channelType = TYPE_PUBLIC,
                    topic = "Gate codes, route handoffs & schedule updates",
                    createdById = "system",
                    createdByName = "Rainbow Pools",
                    memberIds = emptyList(),
                    memberNames = emptyList(),
                    lastMessagePreview = "",
                    lastMessageSender = "",
                    lastMessageAt = baseTime + 2000L,
                    createdAtMillis = baseTime + 2000L
                ),
                ChatChannel(
                    id = DEFAULT_REPAIRS_ID,
                    name = "# Repairs & Parts",
                    channelType = TYPE_PUBLIC,
                    topic = "Equipment troubleshooting, parts & truck swaps",
                    createdById = "system",
                    createdByName = "Rainbow Pools",
                    memberIds = emptyList(),
                    memberNames = emptyList(),
                    lastMessagePreview = "",
                    lastMessageSender = "",
                    lastMessageAt = baseTime + 1000L,
                    createdAtMillis = baseTime + 3000L
                )
            )
        }

        fun directChannelId(techIdA: String, techIdB: String): String {
            val sorted = listOf(techIdA.trim(), techIdB.trim()).sorted()
            val cleanA = sorted[0].replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val cleanB = sorted[1].replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return "dm_${cleanA}_${cleanB}".take(120)
        }

        fun fromJson(obj: JSONObject): ChatChannel? {
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim()
            if (id.isEmpty() || name.isEmpty()) return null
            val memberIdsArr = obj.optJSONArray("memberIds") ?: JSONArray()
            val memberNamesArr = obj.optJSONArray("memberNames") ?: JSONArray()
            val mIds = buildList {
                for (i in 0 until memberIdsArr.length()) {
                    val v = memberIdsArr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            val mNames = buildList {
                for (i in 0 until memberNamesArr.length()) {
                    val v = memberNamesArr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            val type = obj.optString("channelType", TYPE_PUBLIC).uppercase().let {
                if (it in setOf(TYPE_PUBLIC, TYPE_SIDE_CHAT, TYPE_DIRECT)) it else TYPE_PUBLIC
            }
            return ChatChannel(
                id = id,
                name = name.take(80),
                channelType = type,
                topic = obj.optString("topic", "").take(200),
                createdById = obj.optString("createdById", "system").ifBlank { "system" }.take(128),
                createdByName = obj.optString("createdByName", "Team").ifBlank { "Team" }.take(120),
                memberIds = mIds.take(50),
                memberNames = mNames.take(50),
                lastMessagePreview = obj.optString("lastMessagePreview", "").take(240),
                lastMessageSender = obj.optString("lastMessageSender", "").take(120),
                lastMessageAt = obj.optLong("lastMessageAt", 0L).coerceAtLeast(0L),
                createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()).coerceAtLeast(0L),
                isPinned = obj.optBoolean("isPinned", false)
            )
        }

        fun fromFirestoreMap(docId: String, data: Map<String, Any?>): ChatChannel? {
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (docId.isBlank() || name.isBlank()) return null
            val mIds = (data["memberIds"] as? List<*>)?.mapNotNull { it as? String }?.take(50).orEmpty()
            val mNames = (data["memberNames"] as? List<*>)?.mapNotNull { it as? String }?.take(50).orEmpty()
            val rawType = (data["channelType"] as? String)?.uppercase().orEmpty()
            val type = if (rawType in setOf(TYPE_PUBLIC, TYPE_SIDE_CHAT, TYPE_DIRECT)) rawType else TYPE_PUBLIC
            return ChatChannel(
                id = docId,
                name = name.take(80),
                channelType = type,
                topic = (data["topic"] as? String).orEmpty().take(200),
                createdById = (data["createdById"] as? String)?.ifBlank { "system" } ?: "system",
                createdByName = (data["createdByName"] as? String)?.ifBlank { "Team" } ?: "Team",
                memberIds = mIds,
                memberNames = mNames,
                lastMessagePreview = (data["lastMessagePreview"] as? String).orEmpty().take(240),
                lastMessageSender = (data["lastMessageSender"] as? String).orEmpty().take(120),
                lastMessageAt = (data["lastMessageAt"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                createdAtMillis = (data["createdAtMillis"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: System.currentTimeMillis(),
                isPinned = (data["isPinned"] as? Boolean) ?: false
            )
        }
    }

    fun isVisibleTo(techId: String, isAdmin: Boolean): Boolean {
        if (channelType == TYPE_PUBLIC || memberIds.isEmpty()) return true
        if (isAdmin && channelType == TYPE_SIDE_CHAT) return true
        return memberIds.any { it.equals(techId, ignoreCase = true) } || createdById.equals(techId, ignoreCase = true)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("channelType", channelType)
        put("topic", topic)
        put("createdById", createdById)
        put("createdByName", createdByName)
        put("memberIds", JSONArray(memberIds))
        put("memberNames", JSONArray(memberNames))
        put("lastMessagePreview", lastMessagePreview)
        put("lastMessageSender", lastMessageSender)
        put("lastMessageAt", lastMessageAt)
        put("createdAtMillis", createdAtMillis)
        put("isPinned", isPinned)
    }

    fun toFirestoreMap(userId: String? = null, tenantId: String? = null): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "name" to name.trim().take(80).ifBlank { "Team Chat" },
            "channelType" to (if (channelType in setOf(TYPE_PUBLIC, TYPE_SIDE_CHAT, TYPE_DIRECT)) channelType else TYPE_PUBLIC),
            "topic" to topic.take(200),
            "createdById" to createdById.ifBlank { "system" }.take(128),
            "createdByName" to createdByName.ifBlank { "Team" }.take(120),
            "memberIds" to memberIds.take(50),
            "memberNames" to memberNames.take(50),
            "lastMessagePreview" to lastMessagePreview.take(240),
            "lastMessageSender" to lastMessageSender.take(120),
            "lastMessageAt" to lastMessageAt.coerceAtLeast(0L),
            "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
            "isPinned" to isPinned,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!userId.isNullOrBlank()) map["userId"] = userId
        if (!tenantId.isNullOrBlank()) map["tenantId"] = tenantId
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    val id: String = "",
    val channelId: String = ChatChannel.DEFAULT_ALL_HANDS_ID,
    val senderId: String = "",
    val senderName: String = "",
    val senderTruck: String = "",
    val text: String = "",
    val replyToMessageId: String = "",
    val replyToSender: String = "",
    val replyToPreview: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val timestampMillis: Long = System.currentTimeMillis(),
    // Prepared upgrade fields for the dedicated full-page Team Chat experience
    val attachmentUri: String = "",
    val attachmentType: String = "",
    val linkedCustomerId: String = "",
    val linkedCustomerName: String = "",
    val linkedWorkOrderId: String = "",
    val priority: String = PRIORITY_NORMAL,
    val isPinned: Boolean = false
) {
    companion object {
        const val PRIORITY_NORMAL = "NORMAL"
        const val PRIORITY_URGENT = "URGENT"
        val QUICK_REACTIONS = listOf("👍", "✅", "🔧", "👀", "🚨")

        fun fromJson(obj: JSONObject): ChatMessage? {
            val id = obj.optString("id", "").trim()
            val channelId = obj.optString("channelId", "").trim()
            val text = obj.optString("text", "").trim()
            if (id.isEmpty() || channelId.isEmpty() || text.isEmpty()) return null

            val reactionsMap = mutableMapOf<String, List<String>>()
            val reactObj = obj.optJSONObject("reactions")
            if (reactObj != null) {
                val keys = reactObj.keys()
                while (keys.hasNext()) {
                    val emoji = keys.next()
                    val arr = reactObj.optJSONArray(emoji) ?: continue
                    val names = buildList {
                        for (i in 0 until arr.length()) {
                            val n = arr.optString(i, "").trim()
                            if (n.isNotEmpty()) add(n)
                        }
                    }
                    if (names.isNotEmpty()) reactionsMap[emoji] = names
                }
            }

            return ChatMessage(
                id = id,
                channelId = channelId.take(128),
                senderId = obj.optString("senderId", "tech").ifBlank { "tech" }.take(128),
                senderName = obj.optString("senderName", "Technician").ifBlank { "Technician" }.take(120),
                senderTruck = obj.optString("senderTruck", "").take(60),
                text = text.take(1000),
                replyToMessageId = obj.optString("replyToMessageId", "").take(128),
                replyToSender = obj.optString("replyToSender", "").take(120),
                replyToPreview = obj.optString("replyToPreview", "").take(200),
                reactions = reactionsMap,
                timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()).coerceAtLeast(0L),
                attachmentUri = obj.optString("attachmentUri", "").take(500),
                attachmentType = obj.optString("attachmentType", "").take(40),
                linkedCustomerId = obj.optString("linkedCustomerId", "").take(128),
                linkedCustomerName = obj.optString("linkedCustomerName", "").take(120),
                linkedWorkOrderId = obj.optString("linkedWorkOrderId", "").take(128),
                priority = obj.optString("priority", PRIORITY_NORMAL).ifBlank { PRIORITY_NORMAL }.take(20),
                isPinned = obj.optBoolean("isPinned", false)
            )
        }

        fun fromFirestoreMap(docId: String, data: Map<String, Any?>): ChatMessage? {
            val channelId = (data["channelId"] as? String)?.trim().orEmpty()
            val text = (data["text"] as? String)?.trim().orEmpty()
            if (docId.isBlank() || channelId.isBlank() || text.isBlank()) return null

            val rawReactions = data["reactions"] as? Map<*, *>
            val parsedReactions = mutableMapOf<String, List<String>>()
            rawReactions?.forEach { (k, v) ->
                val emoji = k as? String ?: return@forEach
                val names = (v as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty()
                if (names.isNotEmpty()) parsedReactions[emoji] = names
            }

            return ChatMessage(
                id = docId,
                channelId = channelId.take(128),
                senderId = (data["senderId"] as? String)?.ifBlank { "tech" } ?: "tech",
                senderName = (data["senderName"] as? String)?.ifBlank { "Technician" } ?: "Technician",
                senderTruck = (data["senderTruck"] as? String).orEmpty().take(60),
                text = text.take(1000),
                replyToMessageId = (data["replyToMessageId"] as? String).orEmpty().take(128),
                replyToSender = (data["replyToSender"] as? String).orEmpty().take(120),
                replyToPreview = (data["replyToPreview"] as? String).orEmpty().take(200),
                reactions = parsedReactions,
                timestampMillis = (data["timestampMillis"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: System.currentTimeMillis(),
                attachmentUri = (data["attachmentUri"] as? String).orEmpty().take(500),
                attachmentType = (data["attachmentType"] as? String).orEmpty().take(40),
                linkedCustomerId = (data["linkedCustomerId"] as? String).orEmpty().take(128),
                linkedCustomerName = (data["linkedCustomerName"] as? String).orEmpty().take(120),
                linkedWorkOrderId = (data["linkedWorkOrderId"] as? String).orEmpty().take(128),
                priority = (data["priority"] as? String)?.ifBlank { PRIORITY_NORMAL } ?: PRIORITY_NORMAL,
                isPinned = (data["isPinned"] as? Boolean) ?: false
            )
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("channelId", channelId)
        put("senderId", senderId)
        put("senderName", senderName)
        put("senderTruck", senderTruck)
        put("text", text)
        put("replyToMessageId", replyToMessageId)
        put("replyToSender", replyToSender)
        put("replyToPreview", replyToPreview)
        val reactJson = JSONObject()
        reactions.forEach { (emoji, names) ->
            if (names.isNotEmpty()) reactJson.put(emoji, JSONArray(names))
        }
        put("reactions", reactJson)
        put("timestampMillis", timestampMillis)
        if (attachmentUri.isNotBlank()) put("attachmentUri", attachmentUri)
        if (attachmentType.isNotBlank()) put("attachmentType", attachmentType)
        if (linkedCustomerId.isNotBlank()) put("linkedCustomerId", linkedCustomerId)
        if (linkedCustomerName.isNotBlank()) put("linkedCustomerName", linkedCustomerName)
        if (linkedWorkOrderId.isNotBlank()) put("linkedWorkOrderId", linkedWorkOrderId)
        if (priority != PRIORITY_NORMAL) put("priority", priority)
        if (isPinned) put("isPinned", true)
    }

    fun toFirestoreMap(userId: String? = null, tenantId: String? = null): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "channelId" to channelId.take(128),
            "senderId" to senderId.ifBlank { "tech" }.take(128),
            "senderName" to senderName.ifBlank { "Technician" }.take(120),
            "senderTruck" to senderTruck.take(60),
            "text" to text.trim().take(1000),
            "reactions" to reactions.entries.take(16).associate { it.key to it.value.take(50) },
            "timestampMillis" to timestampMillis.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (replyToMessageId.isNotBlank()) map["replyToMessageId"] = replyToMessageId.take(128)
        if (replyToSender.isNotBlank()) map["replyToSender"] = replyToSender.take(120)
        if (replyToPreview.isNotBlank()) map["replyToPreview"] = replyToPreview.take(200)
        if (attachmentUri.isNotBlank()) map["attachmentUri"] = attachmentUri.take(500)
        if (attachmentType.isNotBlank()) map["attachmentType"] = attachmentType.take(40)
        if (linkedCustomerId.isNotBlank()) map["linkedCustomerId"] = linkedCustomerId.take(128)
        if (linkedCustomerName.isNotBlank()) map["linkedCustomerName"] = linkedCustomerName.take(120)
        if (linkedWorkOrderId.isNotBlank()) map["linkedWorkOrderId"] = linkedWorkOrderId.take(128)
        if (priority != PRIORITY_NORMAL) map["priority"] = priority.take(20)
        if (isPinned) map["isPinned"] = true
        if (!userId.isNullOrBlank()) map["userId"] = userId
        if (!tenantId.isNullOrBlank()) map["tenantId"] = tenantId
        return map
    }
}
