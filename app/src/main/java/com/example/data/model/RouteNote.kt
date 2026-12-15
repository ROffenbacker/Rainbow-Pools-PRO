package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Route-wide note or field status update posted by a technician or admin dispatcher
 * from the Route Map section. Syncs across Android Room/SharedPreferences,
 * the Local Wi-Fi Admin Server, and Firestore `users/{uid}/backups/desktop_state`.
 */
data class RouteStatusNote(
    val id: String = "rnote_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val dayOfWeek: String = "Monday",
    val technicianName: String = "",
    val statusTag: String = "Update",
    val message: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
    val source: String = "android",
    val isResolved: Boolean = false
)

object RouteStatusNoteJsonCodec {

    val DEFAULT_STATUS_TAGS: List<String> = listOf(
        "Update",
        "Route Update",
        "On Track",
        "Delay",
        "Weather",
        "Low Stock",
        "Access Issue"
    )

    fun toJsonObject(note: RouteStatusNote): JSONObject {
        return JSONObject().apply {
            put("id", note.id)
            put("dayOfWeek", note.dayOfWeek)
            put("technicianName", note.technicianName)
            put("statusTag", note.statusTag)
            put("message", note.message)
            put("createdAtMillis", note.createdAtMillis)
            put("createdAt", note.createdAtMillis)
            put("lastModified", note.lastModified)
            put("source", note.source)
            put("isResolved", note.isResolved)
        }
    }

    fun fromJsonObject(obj: JSONObject): RouteStatusNote? {
        val message = obj.optString("message", "").trim()
        if (message.isEmpty()) return null
        val created = obj.optLong("createdAtMillis", 0L).takeIf { it > 0L }
            ?: obj.optLong("createdAt", 0L).takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val lastMod = obj.optLong("lastModified", 0L).takeIf { it > 0L } ?: created
        val rawId = obj.optString("id", "").trim()
        val id = rawId.ifEmpty { "rnote_${created}_${message.hashCode().toUInt()}" }
        return RouteStatusNote(
            id = id,
            dayOfWeek = obj.optString("dayOfWeek", "Monday").trim().ifEmpty { "Monday" },
            technicianName = obj.optString("technicianName", "Technician").trim().ifEmpty { "Technician" },
            statusTag = obj.optString("statusTag", "Update").trim().ifEmpty { "Update" },
            message = message.take(600),
            createdAtMillis = created,
            lastModified = lastMod,
            source = obj.optString("source", "android").trim().ifEmpty { "android" },
            isResolved = obj.optBoolean("isResolved", false)
        )
    }

    fun toJsonArrayString(notes: List<RouteStatusNote>): String {
        val arr = JSONArray()
        notes.sortedByDescending { it.createdAtMillis }.forEach { arr.put(toJsonObject(it)) }
        return arr.toString()
    }

    fun fromJsonArrayString(raw: String?): List<RouteStatusNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    fromJsonObject(obj)?.let { add(it) }
                }
            }.sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }
}
