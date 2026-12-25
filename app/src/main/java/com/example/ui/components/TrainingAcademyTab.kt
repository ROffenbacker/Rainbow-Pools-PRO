package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Technician
import com.example.data.model.TechnicianTrainingProgress
import com.example.data.model.TrainingModuleDefinition
import com.example.util.QuizGradingResult
import com.example.util.TrainingAcademyEngine

private val AcademyGreen = Color(0xFF059669)
private val AcademyAmber = Color(0xFFD97706)
private val AcademyBlue = Color(0xFF0284C7)
private val AcademyIndigo = Color(0xFF6366F1)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainingAcademyTab(
    currentTechnicianName: String,
    technicians: List<Technician>,
    progressList: List<TechnicianTrainingProgress>,
    safetyAcknowledgments: Map<String, Long>,
    onSubmitQuiz: (TrainingModuleDefinition, Map<String, Int>) -> QuizGradingResult,
    onAcknowledgeSafety: (String, String) -> Unit,
    initialSubTab: String = "MODULES",
    currentTechnicianId: String = "",
    tenantId: String = "",
    linkedFirebaseUid: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subTab by remember(initialSubTab) { mutableStateOf(initialSubTab) } // MODULES, VIDEOS, FLASHCARDS, TROUBLESHOOT, SAFETY, CERTS
    var trackFilter by remember { mutableStateOf("ALL") } // ALL, CORE, ADV
    var videoTopicFilter by remember { mutableStateOf("All") }
    var activeModuleId by remember { mutableStateOf<String?>(null) }
    var searchTroubleshooting by remember { mutableStateOf("") }
    var cardIdx by remember { mutableIntStateOf(0) }
    var cardFlipped by remember { mutableStateOf(false) }

    val openVideoUrl: (String) -> Unit = { url ->
        val safeUrl = url.trim()
        if (safeUrl.startsWith("https://www.youtube.com/")) {
            val result = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
            if (result.isFailure) {
                Toast.makeText(context, "Unable to open video player on this device.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val techReadiness = remember(currentTechnicianName, currentTechnicianId, tenantId, linkedFirebaseUid, progressList) {
        TrainingAcademyEngine.calculateTechnicianReadinessPercent(currentTechnicianName, progressList, currentTechnicianId, tenantId, linkedFirebaseUid)
    }
    val passedCount = remember(currentTechnicianName, currentTechnicianId, tenantId, linkedFirebaseUid, progressList) {
        progressList.count {
            TrainingAcademyEngine.matchesTechnician(it, currentTechnicianName, currentTechnicianId, tenantId, linkedFirebaseUid) &&
                TrainingAcademyEngine.isAuthoritativelyCertified(it)
        }
    }
    val techXp = remember(currentTechnicianName, currentTechnicianId, tenantId, linkedFirebaseUid, progressList, safetyAcknowledgments) {
        TrainingAcademyEngine.calculateTechnicianXp(currentTechnicianName, progressList, safetyAcknowledgments, currentTechnicianId, tenantId, linkedFirebaseUid)
    }
    val careerTier = remember(techXp) { TrainingAcademyEngine.computeCareerTier(techXp) }
    val tierProgress = remember(careerTier) {
        if (careerTier.nextTierXp <= 0) 1f else (careerTier.currentXp.toFloat() / careerTier.nextTierXp.toFloat()).coerceIn(0f, 1f)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("training_academy_tab")
    ) {
        // Academy Readiness & Career Ladder Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.25.dp, AcademyBlue.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.School, contentDescription = null, tint = AcademyBlue, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Rainbow Pools Training Academy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "$currentTechnicianName • $passedCount/${TrainingAcademyEngine.MODULES.size} certified ($techReadiness%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = AcademyGreen.copy(alpha = 0.14f)) {
                        Text(
                            text = "$techXp XP",
                            fontWeight = FontWeight.Black,
                            color = AcademyGreen,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Career Tier Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AcademyIndigo.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, AcademyIndigo.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.WorkspacePremium, contentDescription = "Career Level", tint = AcademyIndigo, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Level ${careerTier.levelNumber}: ${careerTier.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AcademyIndigo
                                )
                            }
                            Text(
                                text = "Next: ${careerTier.nextTierTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { tierProgress },
                            color = AcademyIndigo,
                            modifier = Modifier.fillMaxWidth().height(5.dp)
                        )
                        Text(careerTier.badgeSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Text(
                    text = "Internal company training certificates only — not accredited industry licenses (e.g., CPO or FL CPC).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "MODULES" to "Courses (${TrainingAcademyEngine.MODULES.size})",
                        "VIDEOS" to "Videos (${TrainingAcademyEngine.TRAINING_VIDEOS.size})",
                        "FLASHCARDS" to "Flashcards",
                        "TROUBLESHOOT" to "Troubleshooting",
                        "SAFETY" to "Chem Safety",
                        "CERTS" to "Team Certs"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = subTab == key,
                            onClick = { subTab = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("academy_subtab_${key.lowercase()}")
                        )
                    }
                }
            }
        }

        when (subTab) {
            "MODULES" -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All Courses (${TrainingAcademyEngine.MODULES.size})",
                        "CORE" to "Core Foundation (4)",
                        "ADV" to "Advanced Exams (4)"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = trackFilter == key,
                            onClick = { trackFilter = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                val filteredModules = remember(trackFilter) {
                    when (trackFilter) {
                        "CORE" -> TrainingAcademyEngine.MODULES.filter { !it.track.contains("Advanced", ignoreCase = true) }
                        "ADV" -> TrainingAcademyEngine.MODULES.filter { it.track.contains("Advanced", ignoreCase = true) }
                        else -> TrainingAcademyEngine.MODULES
                    }
                }

                filteredModules.forEach { module ->
                    val existing = progressList.find {
                        TrainingAcademyEngine.matchesTechnician(it, currentTechnicianName, currentTechnicianId, tenantId, linkedFirebaseUid) && it.moduleId == module.id
                    }
                    val expanded = activeModuleId == module.id
                    val isAdvanced = module.track.contains("Advanced", ignoreCase = true)
                    val isCertified = existing != null && TrainingAcademyEngine.isAuthoritativelyCertified(existing)
                    val accentColor = if (isCertified) AcademyGreen else if (isAdvanced) AcademyIndigo else AcademyBlue
                    val selectedAnswers = remember(module.id) { mutableStateMapOf<String, Int>() }
                    var lastResult by remember(module.id) { mutableStateOf<QuizGradingResult?>(null) }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.2.dp, accentColor.copy(alpha = if (isCertified || isAdvanced) 0.55f else 0.25f)),
                        modifier = Modifier.fillMaxWidth().testTag("academy_module_${module.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${module.track.uppercase()} • +${module.xpPoints} XP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isAdvanced) AcademyIndigo else AcademyBlue
                                    )
                                    Text(module.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    Text(
                                        text = "${module.category} • ${module.durationMinutes} min • ${module.quiz.size} Qs • ${module.passThresholdPercent}% to pass",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCertified && existing != null) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = AcademyGreen.copy(alpha = 0.14f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)) {
                                            Icon(Icons.Default.Verified, contentDescription = "Confirmed by Firebase", tint = AcademyGreen, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("${existing.bestQuizScorePercent}%", color = AcademyGreen, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                            if (existing != null) {
                                val (syncLabel, syncColor) = when (existing.syncStatus) {
                                    com.example.util.CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE,
                                    com.example.util.CloudAcademySyncClient.LEGACY_CONFIRMED_SERVER ->
                                        "Confirmed by Firebase" to AcademyGreen
                                    com.example.util.CloudAcademySyncClient.SYNC_STATUS_PENDING_CLOUD ->
                                        "Pending cloud verification" to AcademyBlue
                                    com.example.util.CloudAcademySyncClient.SYNC_STATUS_PRACTICE_COMPLETED ->
                                        "Practice assessment completed" to AcademyAmber
                                    com.example.util.CloudAcademySyncClient.SYNC_STATUS_CLOUD_FAILED,
                                    "FAILED" ->
                                        "Cloud verification failed" to Color(0xFFDC2626)
                                    else -> "Saved locally" to AcademyAmber
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = syncColor.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = syncLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = syncColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(module.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            if (module.videoUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { openVideoUrl(module.videoUrl) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("academy_video_${module.id}")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Watch Training Video", tint = AcademyBlue, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Watch: ${module.videoChannel} — ${module.videoTitle.take(36)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { activeModuleId = if (expanded) null else module.id },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (expanded) "Hide Lesson & Assessment" else if (isCertified && existing != null) "Review & Retake (${existing.certificateCode})" else if (isAdvanced) "Open Study Guide & Advanced Exam" else "Open Lesson & Take Quiz",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (expanded) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Core Field Lessons", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                        module.keyLessons.forEachIndexed { idx, lesson ->
                                            Text("${idx + 1}. $lesson", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }

                                Text(
                                    text = if (isAdvanced) "Advanced Competency Exam (${module.passThresholdPercent}% to Certify)" else "Competency Assessment (${module.passThresholdPercent}% to Certify)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                module.quiz.forEachIndexed { qIdx, q ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Q${qIdx + 1}: ${q.prompt}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        q.options.forEachIndexed { optIdx, optText ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clickable { selectedAnswers[q.id] = optIdx }
                                            ) {
                                                RadioButton(
                                                    selected = selectedAnswers[q.id] == optIdx,
                                                    onClick = { selectedAnswers[q.id] = optIdx }
                                                )
                                                Text(optText, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        if (lastResult != null) {
                                            Text(
                                                text = "Explanation: ${q.explanation}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AcademyBlue
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        lastResult = onSubmitQuiz(module, selectedAnswers.toMap())
                                    },
                                    enabled = selectedAnswers.size == module.quiz.size,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("academy_submit_quiz_${module.id}")
                                ) {
                                    Text("Grade Assessment (${selectedAnswers.size}/${module.quiz.size} answered)", fontWeight = FontWeight.Bold)
                                }

                                lastResult?.let { res ->
                                    val bannerColor = when {
                                        isCertified -> AcademyGreen
                                        existing?.syncStatus == com.example.util.CloudAcademySyncClient.SYNC_STATUS_CLOUD_FAILED ||
                                            existing?.syncStatus == "FAILED" -> Color(0xFFDC2626)
                                        res.passed && linkedFirebaseUid.isNotBlank() -> AcademyBlue
                                        else -> AcademyAmber
                                    }
                                    val bannerText = when {
                                        isCertified && existing != null ->
                                            "Confirmed by Firebase (${existing.bestQuizScorePercent}%) • +${module.xpPoints} XP • Cert #${existing.certificateCode}"
                                        existing?.syncStatus == com.example.util.CloudAcademySyncClient.SYNC_STATUS_CLOUD_FAILED ||
                                            existing?.syncStatus == "FAILED" ->
                                            "Practice score: ${res.scorePercent}% (${res.correctCount}/${res.totalQuestions}) — Cloud verification failed. Check tenant membership and retry."
                                        res.passed && linkedFirebaseUid.isNotBlank() ->
                                            "Practice score: ${res.scorePercent}% (${res.correctCount}/${res.totalQuestions}) — Pending cloud verification by Firebase for authoritative certificate."
                                        res.passed ->
                                            "Practice assessment completed (${res.scorePercent}% — ${res.correctCount}/${res.totalQuestions}). Sign in with Firebase to earn an authoritative certificate."
                                        else ->
                                            "Practice score: ${res.scorePercent}% (${res.correctCount}/${res.totalQuestions}). Review explanations above and retake to reach ${module.passThresholdPercent}%."
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = bannerColor.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = bannerText,
                                            color = bannerColor,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "VIDEOS" -> {
                val topics = remember { listOf("All") + TrainingAcademyEngine.TRAINING_VIDEOS.map { it.topic }.distinct() }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    topics.forEach { topic ->
                        FilterChip(
                            selected = videoTopicFilter == topic,
                            onClick = { videoTopicFilter = topic },
                            label = { Text(topic, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
                val filteredVideos = remember(videoTopicFilter) {
                    if (videoTopicFilter == "All") TrainingAcademyEngine.TRAINING_VIDEOS
                    else TrainingAcademyEngine.TRAINING_VIDEOS.filter { it.topic == videoTopicFilter }
                }
                filteredVideos.forEach { vid ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, AcademyBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("academy_video_card_${vid.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = AcademyBlue.copy(alpha = 0.14f)) {
                                    Text(vid.topic, color = AcademyBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                                Text("${vid.channel} • ${vid.durationLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(vid.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(vid.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(
                                onClick = { openVideoUrl(vid.url) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AcademyBlue),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Watch Video", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Watch on YouTube", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            "FLASHCARDS" -> {
                val deck = TrainingAcademyEngine.STUDY_FLASHCARDS
                val safeIdx = cardIdx.coerceIn(0, (deck.size - 1).coerceAtLeast(0))
                val card = deck[safeIdx]
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (cardFlipped) AcademyGreen.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.5.dp, if (cardFlipped) AcademyGreen else AcademyIndigo),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cardFlipped = !cardFlipped }
                        .testTag("academy_flashcard_surface")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Style, contentDescription = null, tint = if (cardFlipped) AcademyGreen else AcademyIndigo, modifier = Modifier.size(18.dp))
                            Text("${card.category} • Card ${safeIdx + 1} of ${deck.size}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (cardFlipped) card.back else card.front,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (cardFlipped) "Tap to show question" else "Tap card to reveal answer",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            cardIdx = if (safeIdx > 0) safeIdx - 1 else deck.lastIndex
                            cardFlipped = false
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Previous", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { cardFlipped = !cardFlipped },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(if (cardFlipped) "Hide" else "Flip Card", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            cardIdx = if (safeIdx < deck.lastIndex) safeIdx + 1 else 0
                            cardFlipped = false
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Next", fontWeight = FontWeight.Bold) }
                }
            }

            "TROUBLESHOOT" -> {
                OutlinedTextField(
                    value = searchTroubleshooting,
                    onValueChange = { searchTroubleshooting = it },
                    label = { Text("Search pump, salt cell, heater, algae...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val filtered = remember(searchTroubleshooting) {
                    val q = searchTroubleshooting.trim()
                    if (q.isBlank()) TrainingAcademyEngine.TROUBLESHOOTING_GUIDES
                    else TrainingAcademyEngine.TROUBLESHOOTING_GUIDES.filter {
                        it.symptomTitle.contains(q, true) ||
                            it.equipmentCategory.contains(q, true) ||
                            it.probableCauses.any { c -> c.contains(q, true) }
                    }
                }
                filtered.forEach { guide ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Build, contentDescription = null, tint = AcademyBlue, modifier = Modifier.size(18.dp))
                                Text("${guide.equipmentCategory}: ${guide.symptomTitle}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                            }
                            Text("Diagnostic Checks:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            guide.diagnosticSteps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            Text("Probable Causes:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            guide.probableCauses.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("Recommended Field Fixes:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = AcademyGreen)
                            guide.fieldFixes.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }

            "SAFETY" -> {
                TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.forEach { proc ->
                    val acknowledged = TrainingAcademyEngine.hasSafetyAck(
                        safetyAcknowledgments,
                        proc.id,
                        currentTechnicianName,
                        currentTechnicianId,
                        tenantId,
                        linkedFirebaseUid
                    )
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.2.dp, if (acknowledged) AcademyGreen.copy(alpha = 0.5f) else AcademyAmber.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = if (acknowledged) AcademyGreen else AcademyAmber, modifier = Modifier.size(20.dp))
                                Text(proc.title, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                            }
                            Text(proc.hazardClass, style = MaterialTheme.typography.labelSmall, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                            Text("Required PPE: ${proc.requiredPpe}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            proc.handlingSteps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFDC2626).copy(alpha = 0.08f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Emergency: ${proc.emergencyResponse}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Button(
                                onClick = { onAcknowledgeSafety(proc.id, proc.title) },
                                enabled = !acknowledged,
                                colors = ButtonDefaults.buttonColors(containerColor = if (acknowledged) AcademyGreen else AcademyBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (acknowledged) "Acknowledged (+40 XP) by $currentTechnicianName" else "Sign Safety Acknowledgment (+40 XP)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            else -> {
                val roster = remember(technicians, currentTechnicianName, currentTechnicianId) {
                    val active = technicians.filter { it.isActive }.map { it.id to it.name }
                    val selfPair = currentTechnicianId to currentTechnicianName
                    (active + selfPair)
                        .filter { it.second.isNotBlank() }
                        .distinctBy { (id, name) -> id.ifBlank { name.lowercase() } }
                }
                roster.forEach { (tId, name) ->
                    val rosterUid = if (
                        (tId.isNotBlank() && tId == currentTechnicianId) ||
                        (tId.isBlank() && name.equals(currentTechnicianName, ignoreCase = true))
                    ) {
                        linkedFirebaseUid
                    } else ""
                    val pct = TrainingAcademyEngine.calculateTechnicianReadinessPercent(name, progressList, tId, tenantId, rosterUid)
                    val xp = TrainingAcademyEngine.calculateTechnicianXp(name, progressList, safetyAcknowledgments, tId, tenantId, rosterUid)
                    val tier = TrainingAcademyEngine.computeCareerTier(xp)
                    val earned = progressList.filter {
                        TrainingAcademyEngine.matchesTechnician(it, name, tId, tenantId, rosterUid) &&
                            TrainingAcademyEngine.isAuthoritativelyCertified(it)
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(name, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                                    Text("Lv.${tier.levelNumber} ${tier.title} • $xp XP", style = MaterialTheme.typography.labelSmall, color = AcademyIndigo, fontWeight = FontWeight.Bold)
                                }
                                Text("$pct% (${earned.size}/${TrainingAcademyEngine.MODULES.size})", fontWeight = FontWeight.Bold, color = if (pct == 100) AcademyGreen else AcademyBlue)
                            }
                            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(5.dp))
                            if (earned.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    earned.forEach { prog ->
                                        Surface(shape = RoundedCornerShape(6.dp), color = AcademyGreen.copy(alpha = 0.12f)) {
                                            Text(
                                                text = "${prog.certificateCode.ifBlank { prog.moduleId }} (${prog.bestQuizScorePercent}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AcademyGreen,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text("No modules completed yet.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
