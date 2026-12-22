package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainingAcademyTab(
    currentTechnicianName: String,
    technicians: List<Technician>,
    progressList: List<TechnicianTrainingProgress>,
    safetyAcknowledgments: Map<String, Long>,
    onSubmitQuiz: (TrainingModuleDefinition, Map<String, Int>) -> QuizGradingResult,
    onAcknowledgeSafety: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableStateOf("MODULES") } // MODULES, TROUBLESHOOT, SAFETY, CERTS
    var activeModuleId by remember { mutableStateOf<String?>(null) }
    var searchTroubleshooting by remember { mutableStateOf("") }

    val techReadiness = remember(currentTechnicianName, progressList) {
        TrainingAcademyEngine.calculateTechnicianReadinessPercent(currentTechnicianName, progressList)
    }
    val passedCount = remember(currentTechnicianName, progressList) {
        progressList.count { it.technicianName.equals(currentTechnicianName, ignoreCase = true) && it.passed }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("training_academy_tab")
    ) {
        // Academy Readiness Header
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
                                text = "$currentTechnicianName • $passedCount/${TrainingAcademyEngine.MODULES.size} modules certified ($techReadiness%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = AcademyGreen.copy(alpha = 0.14f)) {
                        Text(
                            text = "$techReadiness%",
                            fontWeight = FontWeight.Black,
                            color = AcademyGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { techReadiness / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "MODULES" to "Courses & Quizzes",
                        "TROUBLESHOOT" to "Troubleshooting",
                        "SAFETY" to "Chem Safety",
                        "CERTS" to "Team Certs"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = subTab == key,
                            onClick = { subTab = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        when (subTab) {
            "MODULES" -> {
                TrainingAcademyEngine.MODULES.forEach { module ->
                    val existing = progressList.find {
                        it.technicianName.equals(currentTechnicianName, ignoreCase = true) && it.moduleId == module.id
                    }
                    val expanded = activeModuleId == module.id
                    val selectedAnswers = remember(module.id) { mutableStateMapOf<String, Int>() }
                    var lastResult by remember(module.id) { mutableStateOf<QuizGradingResult?>(null) }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.2.dp,
                            if (existing?.passed == true) AcademyGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("academy_module_${module.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(module.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    Text(
                                        text = "${module.category} • ${module.durationMinutes} min • ${module.difficulty}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (existing?.passed == true) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = AcademyGreen.copy(alpha = 0.14f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)) {
                                            Icon(Icons.Default.Verified, contentDescription = null, tint = AcademyGreen, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("${existing.bestQuizScorePercent}%", color = AcademyGreen, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                            Text(module.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            OutlinedButton(
                                onClick = { activeModuleId = if (expanded) null else module.id },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Text(
                                    text = if (expanded) "Hide Lesson & Assessment" else if (existing?.passed == true) "Review Module & Cert (${existing.certificateCode})" else "Open Lesson & Take Quiz",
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

                                Text("Competency Assessment (80% to Certify)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                module.quiz.forEachIndexed { qIdx, q ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Q${qIdx + 1}: ${q.prompt}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        q.options.forEachIndexed { optIdx, optText ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    Text("Grade Competency Assessment", fontWeight = FontWeight.Bold)
                                }

                                lastResult?.let { res ->
                                    val c = if (res.passed) AcademyGreen else AcademyAmber
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = c.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (res.passed) {
                                                "CERTIFIED (${res.scorePercent}% — ${res.correctCount}/${res.totalQuestions}) • Certificate #${res.certificateCode}"
                                            } else {
                                                "Score: ${res.scorePercent}% (${res.correctCount}/${res.totalQuestions}). Review explanations above and retake to reach 80%."
                                            },
                                            color = c,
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
                    val ackKey = "$currentTechnicianName::${proc.id}"
                    val acknowledged = safetyAcknowledgments.containsKey(ackKey)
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (acknowledged) "Procedure Acknowledged by $currentTechnicianName" else "Sign Safety Acknowledgment", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            else -> {
                // Team Competency & Certification Tracking Matrix
                val techNames = remember(technicians, currentTechnicianName) {
                    (technicians.filter { it.isActive }.map { it.name } + currentTechnicianName).distinct().filter { it.isNotBlank() }
                }
                techNames.forEach { name ->
                    val pct = TrainingAcademyEngine.calculateTechnicianReadinessPercent(name, progressList)
                    val earned = progressList.filter { it.technicianName.equals(name, true) && it.passed }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                                Text("$pct% Ready (${earned.size}/${TrainingAcademyEngine.MODULES.size})", fontWeight = FontWeight.Bold, color = if (pct == 100) AcademyGreen else AcademyBlue)
                            }
                            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(5.dp))
                            if (earned.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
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
