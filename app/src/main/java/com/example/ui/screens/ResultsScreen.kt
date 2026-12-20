package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity
import com.example.data.local.QuestionEntity
import com.example.ui.components.ScoreRingGauge
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultsScreen(
    attempt: AttemptEntity?,
    questions: List<QuestionEntity>,
    answers: List<AnswerEntity>,
    onRetakeQuiz: (String) -> Unit,
    onPracticeMissed: (String) -> Unit,
    onGenerateAnother: () -> Unit,
    onReturnDashboard: () -> Unit
) {
    if (attempt == null) {
        return
    }
    var filter by remember { mutableStateOf("All") }
    val answersMap = remember(answers) { answers.associateBy { it.questionId } }

    val filteredQuestions = remember(questions, answersMap, filter) {
        when (filter) {
            "Incorrect" -> questions.filter { answersMap[it.id]?.isCorrect != true }
            "Flagged" -> questions.filter { answersMap[it.id]?.isFlagged == true }
            else -> questions
        }
    }

    val mins = attempt.timeSpentSeconds / 60
    val secs = attempt.timeSpentSeconds % 60
    val timeText = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(attempt.quizTitle, style = MaterialTheme.typography.headlineMedium)
                    if (attempt.autoSubmitted) {
                        Surface(color = StatusWarning.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                            Text(
                                "Auto-submitted when timer expired",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    ScoreRingGauge(percentage = attempt.percentage)
                    Text(
                        "${attempt.scoreMarks} / ${attempt.maxMarks} marks earned",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ResultMiniStat("Correct", attempt.correctCount.toString(), StatusSuccess)
                        ResultMiniStat("Incorrect", attempt.incorrectCount.toString(), StatusError)
                        ResultMiniStat("Skipped", attempt.unansweredCount.toString(), StatusWarning)
                        ResultMiniStat("Time", timeText, MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onPracticeMissed(attempt.id) },
                    enabled = attempt.incorrectCount + attempt.unansweredCount > 0,
                    modifier = Modifier.testTag("results_practice_missed_button")
                ) {
                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Practice Missed")
                }
                OutlinedButton(onClick = { onRetakeQuiz(attempt.quizId) }) {
                    Text("Retake")
                }
                OutlinedButton(onClick = onGenerateAnother) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Quiz")
                }
                OutlinedButton(
                    onClick = onReturnDashboard,
                    modifier = Modifier.testTag("results_return_home_button")
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dashboard")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Answer Review", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("All", "Incorrect", "Flagged").forEach { tab ->
                        FilterChip(
                            selected = filter == tab,
                            onClick = { filter = tab },
                            label = { Text(tab) }
                        )
                    }
                }
            }
        }

        itemsIndexed(filteredQuestions, key = { _, q -> q.id }) { idx, q ->
            val ans = answersMap[q.id]
            val isCorrect = ans?.isCorrect == true
            val studentAns = ans?.selectedAnswer.orEmpty().ifBlank { "No answer provided" }
            val borderColor = if (isCorrect) StatusSuccess.copy(alpha = 0.45f) else StatusError.copy(alpha = 0.45f)

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Q${idx + 1} · ${listOf(q.chapterRef, q.topicRef).filter { it.isNotBlank() }.joinToString(" / ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = if (isCorrect) "Correct" else "Incorrect",
                            tint = if (isCorrect) StatusSuccess else StatusError,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(q.prompt, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Your answer: $studentAns",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCorrect) StatusSuccess else StatusError,
                        fontWeight = FontWeight.Medium
                    )
                    if (!isCorrect) {
                        Text(
                            text = "Correct answer: ${q.correctAnswer}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Explanation", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultMiniStat(label: String, value: String, tint: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = tint, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
