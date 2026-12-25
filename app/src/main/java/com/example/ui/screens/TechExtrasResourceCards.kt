package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.TechnicianTrainingProgress
import com.example.data.repository.SyncInfo
import com.example.util.ChemicalCalculator
import com.example.util.TrainingAcademyEngine
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

internal const val EXTRAS_PREF_FILE = "rp_tech_extras_pref"

internal data class ShiftEntry(
    val id: String,
    val dateKey: String,
    val clockInMs: Long,
    val clockOutMs: Long,
    val breakMinutes: Int
)

internal data class TechNotebookEntry(
    val id: String,
    val tag: String,
    val title: String,
    val body: String,
    val createdAtMs: Long
)

private data class CompanyPlaybookSop(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val steps: List<String>
)

private val COMPANY_PLAYBOOKS = listOf(
    CompanyPlaybookSop(
        id = "pb_weekly",
        title = "Weekly Sparkling Service Standard",
        badge = "Core SOP",
        summary = "Consistent 7-step visit sequence for every residential & commercial pool.",
        steps = listOf(
            "Test FC, TC, pH, TA, CYA (and salt on SWG pools) before dosing.",
            "Empty skimmer and pump baskets; check lid O-ring lubrication.",
            "Skim surface, brush waterline tile, walls, and steps.",
            "Vacuum or verify robotic cleaner cycle; record clean/dirty filter PSI.",
            "Dose chemicals safely by deep end with pump running; never mix acid and chlorine.",
            "Capture clear pool photo proof, note anomalies, and latch/lock gate behind you."
        )
    ),
    CompanyPlaybookSop(
        id = "pb_green",
        title = "Green-to-Clean Recovery Playbook",
        badge = "Algae",
        summary = "High-efficiency SLAM sequence that avoids repeated callbacks.",
        steps = listOf(
            "Lower pH to 7.2 first so shock chlorine hits maximum HOCl strength.",
            "Check CYA: set shock target to 40% of CYA (e.g., 40 CYA -> 16 ppm FC).",
            "Brush walls and floor thoroughly, then circulate 24 hours continuously.",
            "Clean or backwash filter once pressure rises 8–10 PSI above clean baseline.",
            "Re-test FC after sunset; hold target until water is crystal clear and CC <= 0.5 ppm."
        )
    ),
    CompanyPlaybookSop(
        id = "pb_salt_wash",
        title = "Salt Cell Inspection & Acid Wash",
        badge = "SWG Safety",
        summary = "Extend cell blade life by washing only when scale is actually present.",
        steps = listOf(
            "Power down controller/breaker completely before loosening cell unions.",
            "Visually inspect titanium plates; rinse loose debris with garden hose first.",
            "Only if calcium scale bridges plates, soak in 4:1 water-to-muriatic-acid mix.",
            "Always pour acid INTO water outdoors wearing goggles & acid-resistant gloves.",
            "Rinse thoroughly, verify flow switch alignment, and re-check salt & amp draw."
        )
    ),
    CompanyPlaybookSop(
        id = "pb_commercial",
        title = "Commercial Health Dept Readiness",
        badge = "Compliance",
        summary = "Fast audit checklist for HOA, hotel, and condo pools.",
        steps = listOf(
            "Confirm DPD readings meet state code (FC 1–10 ppm, pH 7.2–7.8, flow GPM log).",
            "Verify self-closing, self-latching gate and unobstructed rescue gear/shepherd hook.",
            "Check main drain cover integrity, expiration date, and emergency shutoff switch.",
            "Record turnover rate, backwash date, and sign compliance inspection log."
        )
    )
)

internal fun sanitizeKeyPart(raw: String): String =
    raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "tech" }

internal fun loadNotebookEntries(context: Context, techName: String): List<TechNotebookEntry> {
    val prefs = context.getSharedPreferences(EXTRAS_PREF_FILE, Context.MODE_PRIVATE)
    val raw = prefs.getString("notes_${sanitizeKeyPart(techName)}", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            TechNotebookEntry(
                id = o.optString("id", "n_$idx"),
                tag = o.optString("tag", "Field Note"),
                title = o.optString("title", ""),
                body = o.optString("body", ""),
                createdAtMs = o.optLong("createdAtMs", 0L)
            )
        }
    }.getOrDefault(emptyList())
}

internal fun saveNotebookEntries(context: Context, techName: String, list: List<TechNotebookEntry>) {
    val arr = JSONArray()
    list.take(40).forEach { e ->
        arr.put(
            JSONObject()
                .put("id", e.id)
                .put("tag", e.tag)
                .put("title", e.title)
                .put("body", e.body)
                .put("createdAtMs", e.createdAtMs)
        )
    }
    context.getSharedPreferences(EXTRAS_PREF_FILE, Context.MODE_PRIVATE)
        .edit()
        .putString("notes_${sanitizeKeyPart(techName)}", arr.toString())
        .apply()
}

internal fun loadShiftHistory(context: Context, techName: String): List<ShiftEntry> {
    val prefs = context.getSharedPreferences(EXTRAS_PREF_FILE, Context.MODE_PRIVATE)
    val raw = prefs.getString("shifts_${sanitizeKeyPart(techName)}", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            ShiftEntry(
                id = o.optString("id", "s_$idx"),
                dateKey = o.optString("dateKey", ""),
                clockInMs = o.optLong("clockInMs", 0L),
                clockOutMs = o.optLong("clockOutMs", 0L),
                breakMinutes = o.optInt("breakMinutes", 0)
            )
        }
    }.getOrDefault(emptyList())
}

internal fun saveShiftHistory(context: Context, techName: String, list: List<ShiftEntry>) {
    val arr = JSONArray()
    list.take(14).forEach { s ->
        arr.put(
            JSONObject()
                .put("id", s.id)
                .put("dateKey", s.dateKey)
                .put("clockInMs", s.clockInMs)
                .put("clockOutMs", s.clockOutMs)
                .put("breakMinutes", s.breakMinutes)
        )
    }
    context.getSharedPreferences(EXTRAS_PREF_FILE, Context.MODE_PRIVATE)
        .edit()
        .putString("shifts_${sanitizeKeyPart(techName)}", arr.toString())
        .apply()
}

internal fun formatElapsedClock(elapsedMs: Long): String {
    val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
}

@Composable
internal fun ExtrasSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    tag: String = "",
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
internal fun ShiftClockCard(
    techName: String,
    activeClockInMs: Long,
    activeBreakStartMs: Long,
    accumulatedBreakMs: Long,
    shiftHistory: List<ShiftEntry>,
    onClockIn: () -> Unit,
    onToggleBreak: () -> Unit,
    onClockOut: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeClockInMs, activeBreakStartMs) {
        if (activeClockInMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val isClockedIn = activeClockInMs > 0L
    val isOnBreak = isClockedIn && activeBreakStartMs > 0L
    val currentBreakMs = accumulatedBreakMs + if (isOnBreak) (nowMs - activeBreakStartMs).coerceAtLeast(0L) else 0L
    val netShiftMs = if (isClockedIn) (nowMs - activeClockInMs - currentBreakMs).coerceAtLeast(0L) else 0L
    val statusColor = when {
        isOnBreak -> Color(0xFFD97706)
        isClockedIn -> Color(0xFF059669)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when {
        isOnBreak -> "ON BREAK"
        isClockedIn -> "ON SHIFT"
        else -> "OFF SHIFT"
    }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.US) }

    ExtrasSectionCard(
        icon = Icons.Filled.Schedule,
        title = "Shift Management & Break Clock",
        subtitle = "Personal shift timer for $techName • Saved locally",
        accent = statusColor,
        tag = "tech_extras_shift_card",
        trailing = {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = statusColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (isClockedIn) formatElapsedClock(netShiftMs) else "00:00:00",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isClockedIn) {
                            "Clocked in ${timeFmt.format(Date(activeClockInMs))} • Break ${(currentBreakMs / 60_000L)}m"
                        } else {
                            "Tap Clock In when starting your route"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isClockedIn) {
                Button(
                    onClick = onClockIn,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shift_clock_in_btn")
                ) {
                    Text("Clock In", fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = onToggleBreak,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shift_break_btn")
                ) {
                    Text(if (isOnBreak) "Resume" else "Break", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onClockOut,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shift_clock_out_btn")
                ) {
                    Text("Clock Out", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        if (shiftHistory.isNotEmpty()) {
            HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Text(
                text = "Recent Logged Shifts",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            shiftHistory.take(4).forEach { s ->
                val netMin = (((s.clockOutMs - s.clockInMs) / 60_000L) - s.breakMinutes).coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${s.dateKey} • ${timeFmt.format(Date(s.clockInMs))} – ${timeFmt.format(Date(s.clockOutMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${netMin / 60}h ${netMin % 60}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun TruckInventoryAndPartsCard(
    chemicals: List<ChemicalEntity>,
    onRestockChemical: (ChemicalEntity) -> Unit,
    onRequestPartToChat: (item: String, qty: String, notes: String) -> Unit
) {
    var partName by rememberSaveable { mutableStateOf("") }
    var partQty by rememberSaveable { mutableStateOf("1") }
    var partNotes by rememberSaveable { mutableStateOf("") }
    var lastRequestedMsg by remember { mutableStateOf("") }

    val lowCount = remember(chemicals) {
        chemicals.count { it.quantity <= it.reorderThreshold }
    }

    ExtrasSectionCard(
        icon = Icons.Filled.Inventory2,
        title = "Truck Inventory & Parts Requests",
        subtitle = if (lowCount > 0) "$lowCount low-stock item(s) • Connected to live inventory" else "Live chemical stock & 1-tap dispatch requests",
        accent = if (lowCount > 0) Color(0xFFD97706) else Color(0xFF0284C7),
        tag = "tech_extras_inventory_card"
    ) {
        if (chemicals.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No chemical inventory SKUs loaded yet. Use the parts request form below to ping dispatch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            val sorted = remember(chemicals) {
                chemicals.sortedBy { if (it.quantity <= it.reorderThreshold) 0 else 1 }.take(8)
            }
            sorted.forEach { chem ->
                val isLow = chem.quantity <= chem.reorderThreshold
                val qtyStr = if (chem.quantity % 1.0 == 0.0) chem.quantity.toInt().toString() else String.format(Locale.US, "%.1f", chem.quantity)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLow) Color(0xFFD97706).copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isLow) Color(0xFFD97706).copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = chem.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLow) {
                                    Text(
                                        text = "LOW",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFB45309)
                                    )
                                }
                            }
                            Text(
                                text = "$qtyStr ${chem.unit} • Reorder ${chem.reorderThreshold.toInt()} • ${chem.location}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onRequestPartToChat("${chem.name} (${chem.unit})", "Restock", "Current stock: $qtyStr ${chem.unit} at ${chem.location}")
                                lastRequestedMsg = "Requested restock for ${chem.name}"
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Request", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Text(
            text = "Request Parts / Supplies (Posts to Team Chat)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = partName,
                onValueChange = { partName = it },
                label = { Text("Part or chemical name") },
                singleLine = true,
                modifier = Modifier.weight(2f)
            )
            OutlinedTextField(
                value = partQty,
                onValueChange = { partQty = it },
                label = { Text("Qty") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.9f)
            )
        }
        OutlinedTextField(
            value = partNotes,
            onValueChange = { partNotes = it },
            label = { Text("Truck #, customer stop, or brand/SKU (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val cleanItem = partName.trim()
                if (cleanItem.isNotEmpty()) {
                    onRequestPartToChat(cleanItem, partQty.ifBlank { "1" }, partNotes.trim())
                    lastRequestedMsg = "Sent parts request for $cleanItem to Team Chat"
                    partName = ""
                    partNotes = ""
                }
            },
            enabled = partName.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("tech_extras_request_part_btn")
        ) {
            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Send Request to Dispatch", fontWeight = FontWeight.Bold)
        }
        if (lastRequestedMsg.isNotBlank()) {
            Text(
                text = "✓ $lastRequestedMsg",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF059669)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ValidatedCalculatorsSuiteCard(
    companyParameters: CompanyChemicalParameters,
    onOpenFullWaterLab: () -> Unit
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0=Dosage, 1=LSI, 2=CYA/FC, 3=Turnover

    ExtrasSectionCard(
        icon = Icons.Filled.Calculate,
        title = "Validated Pool Calculators",
        subtitle = "Uses live company dosing units & exact saturation math",
        accent = Color(0xFF0891B2),
        tag = "tech_extras_calc_suite_card",
        trailing = {
            TextButton(
                onClick = onOpenFullWaterLab,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Full Lab", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Volume & Dose", "LSI Balance", "CYA / FC", "Turnover").forEachIndexed { idx, label ->
                FilterChip(
                    selected = mode == idx,
                    onClick = { mode = idx },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("calc_mode_$idx")
                )
            }
        }

        when (mode) {
            0 -> {
                var shape by rememberSaveable { mutableStateOf("RECT") }
                var lengthText by rememberSaveable { mutableStateOf("30") }
                var widthText by rememberSaveable { mutableStateOf("15") }
                var depthText by rememberSaveable { mutableStateOf("5") }
                var fcText by rememberSaveable { mutableStateOf("1.5") }
                var phText by rememberSaveable { mutableStateOf("7.7") }
                var alkText by rememberSaveable { mutableStateOf("75") }
                var saltText by rememberSaveable { mutableStateOf("2700") }

                val factor = when (shape) {
                    "OVAL" -> 6.7
                    "KIDNEY" -> 7.0
                    else -> 7.5
                }
                val l = lengthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val w = widthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val d = depthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val gallons = (l * w * d * factor).toInt().coerceAtLeast(0)
                val plan = remember(gallons, fcText, phText, alkText, saltText, companyParameters) {
                    ChemicalCalculator.calculateDosage(
                        gallons = gallons,
                        freeChlorine = fcText.toDoubleOrNull() ?: 3.0,
                        pH = phText.toDoubleOrNull() ?: 7.4,
                        alkalinity = alkText.toIntOrNull() ?: 100,
                        saltPpm = saltText.toIntOrNull() ?: 3200,
                        isSaltwater = true,
                        parameters = companyParameters
                    )
                }
                val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("RECT" to "Rectangular", "KIDNEY" to "Kidney", "OVAL" to "Oval").forEach { (k, label) ->
                        FilterChip(selected = shape == k, onClick = { shape = k }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = lengthText, onValueChange = { lengthText = it }, label = { Text("Len ft") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = widthText, onValueChange = { widthText = it }, label = { Text("Wid ft") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = depthText, onValueChange = { depthText = it }, label = { Text("Depth") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = fcText, onValueChange = { fcText = it }, label = { Text("FC") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = phText, onValueChange = { phText = it }, label = { Text("pH") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = alkText, onValueChange = { alkText = it }, label = { Text("TA") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = saltText, onValueChange = { saltText = it }, label = { Text("Salt") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Estimated Volume: ${nf.format(gallons)} gal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("• ${plan.chlorineAdvice}", style = MaterialTheme.typography.bodySmall)
                        Text("• ${plan.acidAdvice}", style = MaterialTheme.typography.bodySmall)
                        Text("• ${plan.alkalinityAdvice}", style = MaterialTheme.typography.bodySmall)
                        Text("• ${plan.saltAdvice}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            1 -> {
                var phText by rememberSaveable { mutableStateOf("7.5") }
                var tempText by rememberSaveable { mutableStateOf("82") }
                var calciumText by rememberSaveable { mutableStateOf("300") }
                var alkText by rememberSaveable { mutableStateOf("90") }
                var cyaText by rememberSaveable { mutableStateOf("40") }
                var tdsText by rememberSaveable { mutableStateOf("1000") }

                val ph = phText.toDoubleOrNull() ?: 7.5
                val tempF = tempText.toDoubleOrNull() ?: 82.0
                val ca = calciumText.toDoubleOrNull() ?: 300.0
                val alk = alkText.toDoubleOrNull() ?: 90.0
                val cya = cyaText.toDoubleOrNull() ?: 40.0
                val tds = tdsText.toDoubleOrNull() ?: 1000.0
                val (lsi, verdict) = remember(ph, tempF, ca, alk, cya, tds) {
                    TrainingAcademyEngine.calculateLsi(ph, tempF, ca, alk, cya, tds)
                }
                val lsiColor = when {
                    lsi < -0.30 -> Color(0xFFDC2626)
                    lsi > 0.30 -> Color(0xFFD97706)
                    else -> Color(0xFF059669)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = phText, onValueChange = { phText = it }, label = { Text("pH") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tempText, onValueChange = { tempText = it }, label = { Text("Temp °F") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = calciumText, onValueChange = { calciumText = it }, label = { Text("CH") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = alkText, onValueChange = { alkText = it }, label = { Text("TA") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = cyaText, onValueChange = { cyaText = it }, label = { Text("CYA") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tdsText, onValueChange = { tdsText = it }, label = { Text("TDS") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = lsiColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, lsiColor.copy(alpha = 0.38f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = String.format(Locale.US, "LSI: %+.2f — %s", lsi, verdict),
                            color = lsiColor,
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Ideal: −0.30 to +0.30 • Carbonate Alk: ${(alk - cya * 0.33).coerceAtLeast(1.0).toInt()} ppm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            2 -> {
                var cyaText by rememberSaveable { mutableStateOf("50") }
                val cya = (cyaText.toDoubleOrNull() ?: 50.0).coerceIn(0.0, 200.0)
                val minFc = cya * 0.075
                val targetLow = cya * 0.10
                val targetHigh = cya * 0.13
                val slamFc = cya * 0.40
                OutlinedTextField(
                    value = cyaText,
                    onValueChange = { cyaText = it },
                    label = { Text("Current CYA / Stabilizer (ppm)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Minimum FC Floor (7.5%): ${String.format(Locale.US, "%.1f", minFc)} ppm",
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "• Daily Target Range: ${String.format(Locale.US, "%.1f", targetLow)} – ${String.format(Locale.US, "%.1f", targetHigh)} ppm",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Green-to-Clean Shock (SLAM 40%): ${String.format(Locale.US, "%.0f", slamFc)} ppm",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (cya >= 80) {
                            Text(
                                text = "⚠ High CYA detected: consider partial drain/refill to keep chlorine effective.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> {
                var galText by rememberSaveable { mutableStateOf("18000") }
                var gpmText by rememberSaveable { mutableStateOf("45") }
                val gal = (galText.toDoubleOrNull() ?: 18000.0).coerceAtLeast(100.0)
                val gpm = (gpmText.toDoubleOrNull() ?: 45.0).coerceAtLeast(1.0)
                val hrsPerTurn = gal / (gpm * 60.0)
                val resRecommended = hrsPerTurn.coerceIn(6.0, 14.0)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = galText, onValueChange = { galText = it }, label = { Text("Pool Gallons") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = gpmText, onValueChange = { gpmText = it }, label = { Text("Flow (GPM)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "1 Full Turnover: ${String.format(Locale.US, "%.1f", hrsPerTurn)} hrs",
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "• Residential daily target: ~${String.format(Locale.US, "%.1f", resRecommended)} hrs/day",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Commercial 6-hr code flow needed: ${ceil(gal / 360.0).toInt()} GPM",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickIssueReportCard(
    customers: List<Customer>,
    prefillIssueNote: String,
    prefillCategory: String,
    onSubmitIssue: (customer: Customer, category: String, priority: String, details: String, alertChat: Boolean) -> Unit
) {
    var issueCategory by rememberSaveable(prefillCategory) { mutableStateOf(prefillCategory.ifBlank { "Equipment Fault" }) }
    var priority by rememberSaveable { mutableStateOf("High") }
    var details by rememberSaveable(prefillIssueNote) { mutableStateOf(prefillIssueNote) }
    var alertTeamChat by rememberSaveable { mutableStateOf(true) }
    var selectedCustomerId by rememberSaveable { mutableStateOf(customers.firstOrNull()?.id.orEmpty()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmationMsg by remember { mutableStateOf("") }

    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId } ?: customers.firstOrNull()

    ExtrasSectionCard(
        icon = Icons.Filled.ReportProblem,
        title = "Quick Equipment & Safety Report",
        subtitle = "Creates a live OPEN Work Order in Admin Dispatch",
        accent = Color(0xFFDC2626),
        tag = "tech_extras_issue_report_card"
    ) {
        if (customers.isEmpty()) {
            Text(
                text = "No assigned accounts loaded yet. Sync your route to file customer-linked issues.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Customer: ${selectedCustomer?.name ?: "Select account"}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    customers.take(25).forEach { cust ->
                        DropdownMenuItem(
                            text = { Text(cust.name) },
                            onClick = {
                                selectedCustomerId = cust.id
                                menuExpanded = false
                            }
                        )
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Equipment Fault", "Safety Hazard", "Leak / Plumbing", "Electrical").forEach { cat ->
                    FilterChip(
                        selected = issueCategory == cat,
                        onClick = { issueCategory = cat },
                        label = { Text(cat, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Normal", "High", "Urgent").forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
            OutlinedTextField(
                value = details,
                onValueChange = { details = it },
                label = { Text("Describe fault, error code, or safety risk...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Also alert crew in Team Chat",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Switch(checked = alertTeamChat, onCheckedChange = { alertTeamChat = it })
            }
            Button(
                onClick = {
                    val cust = selectedCustomer ?: return@Button
                    onSubmitIssue(cust, issueCategory, priority, details.trim(), alertTeamChat)
                    confirmationMsg = "Filed $issueCategory ($priority) for ${cust.name}"
                    details = ""
                },
                enabled = selectedCustomer != null && details.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("tech_extras_submit_issue_btn")
            ) {
                Text("Submit Issue to Dispatch", fontWeight = FontWeight.Bold, color = Color.White)
            }
            if (confirmationMsg.isNotBlank()) {
                Text(
                    text = "✓ $confirmationMsg",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF059669)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeamAssistQuickCard(
    unreadCount: Int,
    onSendQuickPing: (String) -> Unit,
    onOpenFullChat: () -> Unit
) {
    var sentNotice by remember { mutableStateOf("") }
    val templates = listOf(
        "Need 2nd opinion on pump/heater",
        "Running ~15 min behind route",
        "Low on liquid chlorine — need drop",
        "Gate locked / no pool access"
    )
    ExtrasSectionCard(
        icon = Icons.Filled.Chat,
        title = "Team Chat & Tech Assist",
        subtitle = if (unreadCount > 0) "$unreadCount unread message(s) • 1-tap dispatch pings" else "Reach dispatch & senior techs instantly",
        accent = Color(0xFF059669),
        tag = "tech_extras_team_assist_card",
        trailing = {
            OutlinedButton(
                onClick = onOpenFullChat,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (unreadCount > 0) "Open ($unreadCount)" else "Open Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            templates.forEach { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable {
                            onSendQuickPing("[TECH ASSIST] $msg")
                            sentNotice = "Sent: $msg"
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(msg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (sentNotice.isNotBlank()) {
            Text(
                text = "✓ $sentNotice",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF059669),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldNotebookAndPlaybooksCard(
    notes: List<TechNotebookEntry>,
    onAddNote: (tag: String, title: String, body: String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onShareNoteToChat: (TechNotebookEntry) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0=Notebook, 1=Playbooks
    var noteTitle by rememberSaveable { mutableStateOf("") }
    var noteBody by rememberSaveable { mutableStateOf("") }
    var noteTag by rememberSaveable { mutableStateOf("Equipment") }
    var expandedSopId by rememberSaveable { mutableStateOf(COMPANY_PLAYBOOKS.first().id) }

    ExtrasSectionCard(
        icon = if (tab == 0) Icons.Filled.Bookmark else Icons.Filled.MenuBook,
        title = "Field Notebook & Company Playbooks",
        subtitle = "Personal truck notes + official Rainbow Pools SOPs",
        accent = Color(0xFF6366F1),
        tag = "tech_extras_notebook_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("My Notes (${notes.size})", fontWeight = FontWeight.Bold) })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Playbooks (${COMPANY_PLAYBOOKS.size})", fontWeight = FontWeight.Bold) })
        }

        if (tab == 0) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Equipment", "Chemistry", "Gate / Dog", "Reminder").forEach { t ->
                    FilterChip(selected = noteTag == t, onClick = { noteTag = t }, label = { Text(t, fontSize = 11.sp) })
                }
            }
            OutlinedTextField(
                value = noteTitle,
                onValueChange = { noteTitle = it },
                label = { Text("Short title (e.g., Smith pump union size)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteBody,
                onValueChange = { noteBody = it },
                label = { Text("Field note details...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (noteTitle.isNotBlank() || noteBody.isNotBlank()) {
                        onAddNote(noteTag, noteTitle.trim().ifBlank { noteTag }, noteBody.trim())
                        noteTitle = ""
                        noteBody = ""
                    }
                },
                enabled = noteTitle.isNotBlank() || noteBody.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("notebook_add_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Note", fontWeight = FontWeight.Bold)
            }
            notes.forEach { n ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(n.tag.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                Text(n.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold)
                            }
                            IconButton(onClick = { onShareNoteToChat(n) }) {
                                Icon(Icons.Filled.Share, contentDescription = "Share note to Team Chat", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteNote(n.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete note", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (n.body.isNotBlank()) {
                            Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            COMPANY_PLAYBOOKS.forEach { sop ->
                val isOpen = expandedSopId == sop.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedSopId = if (isOpen) "" else sop.id }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sop.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold)
                                Text("${sop.badge} • ${sop.summary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                imageVector = if (isOpen) Icons.Filled.Assessment else Icons.Filled.PlayArrow,
                                contentDescription = if (isOpen) "Expanded" else "Expand SOP",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                sop.steps.forEachIndexed { idx, step ->
                                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TechnicianAchievementsCard(
    techName: String,
    progressList: List<TechnicianTrainingProgress>,
    safetyAckCount: Int,
    truckChecksDone: Int,
    truckChecksTotal: Int,
    shiftsLoggedCount: Int,
    notesCount: Int,
    techId: String = "",
    tenantId: String = "",
    linkedAuthUid: String = ""
) {
    val passedCount = progressList.count {
        TrainingAcademyEngine.matchesTechnician(it, techName, techId, tenantId, linkedAuthUid) && it.passed
    }
    val xp = remember(techName, progressList, safetyAckCount, truckChecksDone, shiftsLoggedCount, notesCount) {
        (passedCount * 150) + (safetyAckCount * 40) + (if (truckChecksDone >= truckChecksTotal) 50 else 0) + (shiftsLoggedCount * 20) + (notesCount * 10)
    }
    val (level, rankTitle, nextXp) = when {
        xp >= 1200 -> Triple(5, "Master Pool Specialist", 1500)
        xp >= 800 -> Triple(4, "Senior Diagnostics Pro", 1200)
        xp >= 450 -> Triple(3, "Certified Route Tech", 800)
        xp >= 180 -> Triple(2, "Field Technician II", 450)
        else -> Triple(1, "Apprentice Tech", 180)
    }
    val badges = listOf(
        Triple("Safety First", "Ack 2+ protocols", safetyAckCount >= 2),
        Triple("Road Ready", "Complete daily pre-flight", truckChecksDone >= truckChecksTotal),
        Triple("Water Chemist", "Pass 2+ exams", passedCount >= 2),
        Triple("Master Certified", "Pass all ${TrainingAcademyEngine.MODULES.size} exams", passedCount >= TrainingAcademyEngine.MODULES.size),
        Triple("Field Logger", "Save 1+ truck note", notesCount >= 1),
        Triple("Shift Pro", "Log 1+ full shift", shiftsLoggedCount >= 1)
    )

    ExtrasSectionCard(
        icon = Icons.Filled.EmojiEvents,
        title = "Career Growth & Achievements",
        subtitle = "Level $level • $rankTitle • $xp / $nextXp XP",
        accent = Color(0xFFD97706),
        tag = "tech_extras_achievements_card"
    ) {
        LinearProgressIndicator(
            progress = { (xp.toFloat() / nextXp.coerceAtLeast(1)).coerceIn(0f, 1f) },
            color = Color(0xFFD97706),
            trackColor = Color(0xFFD97706).copy(alpha = 0.16f),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            badges.forEach { (label, hint, unlocked) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (unlocked) Color(0xFF059669).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (unlocked) Color(0xFF059669).copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (unlocked) Icons.Filled.CheckCircle else Icons.Filled.EmojiEvents,
                            contentDescription = label,
                            tint = if (unlocked) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                            Text(hint, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PersonalSyncRecoveryCard(
    syncInfo: SyncInfo,
    cachedCustomersCount: Int,
    cachedReportsCount: Int,
    cachedWorkOrdersCount: Int,
    onSyncNow: () -> Unit
) {
    val accent = when {
        !syncInfo.isOnline -> Color(0xFFD97706)
        syncInfo.pendingCount > 0 -> Color(0xFF0284C7)
        else -> Color(0xFF059669)
    }
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }
    val lastSyncLabel = if (syncInfo.lastSyncTimestamp > 0L) fmt.format(Date(syncInfo.lastSyncTimestamp)) else "Waiting for first sync"

    ExtrasSectionCard(
        icon = if (syncInfo.isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
        title = "Personal Sync & Offline Recovery",
        subtitle = if (syncInfo.isOnline) "Connected • Last sync $lastSyncLabel" else "Offline Mode — local work safely queued",
        accent = accent,
        tag = "tech_extras_sync_recovery_card"
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = syncInfo.message.ifBlank { if (syncInfo.isOnline) "Ready to sync" else "Working offline" },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = "Pending uploads: ${syncInfo.pendingCount} total (${syncInfo.pendingReportsCount} reports • ${syncInfo.pendingReadingsCount} readings • ${syncInfo.pendingPhotosCount} photos • ${syncInfo.pendingStopsCount} stops)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Offline cache ready: $cachedCustomersCount accounts • $cachedReportsCount reports • $cachedWorkOrdersCount work orders",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = onSyncNow,
            enabled = !syncInfo.isSyncing,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("tech_extras_sync_now_btn")
        ) {
            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (syncInfo.isSyncing) "Syncing Cloud & Cache..." else "Sync Now & Refresh Offline Cache",
                fontWeight = FontWeight.Bold
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = Icons.Filled.HealthAndSafety,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Your checklists, notes, drafts, and photos stay saved on this device if signal drops.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
