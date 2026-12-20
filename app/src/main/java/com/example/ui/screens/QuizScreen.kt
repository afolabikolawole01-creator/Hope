package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.OutlinedFlag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity
import com.example.data.local.QuestionEntity
import com.example.data.model.QuestionType
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay
import org.json.JSONArray

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(
    attempt: AttemptEntity?,
    questions: List<QuestionEntity>,
    savedAnswers: List<AnswerEntity>,
    onSaveAnswer: (QuestionEntity, String, Boolean) -> Unit,
    onUpdateProgress: (Int, Long, Long) -> Unit,
    onSubmit: (Long, Boolean) -> Unit,
    onExit: () -> Unit
) {
    if (attempt == null || questions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Loading assessment…", style = MaterialTheme.typography.titleMedium)
        }
        return
    }

    val answersById = remember(savedAnswers) { savedAnswers.associateBy { it.questionId } }
    var currentIndex by remember(attempt.id) {
        mutableIntStateOf(attempt.currentQuestionIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0)))
    }
    var elapsedSeconds by remember(attempt.id) { mutableLongStateOf(attempt.timeSpentSeconds) }
    var remainingSeconds by remember(attempt.id) { mutableLongStateOf(attempt.remainingSeconds) }
    var showPalette by remember { mutableStateOf(false) }
    var showSubmitConfirm by remember { mutableStateOf(false) }
    var submittedAuto by remember { mutableStateOf(false) }

    // Live timer loop with auto-submit when timed quiz expires
    LaunchedEffect(attempt.id, attempt.isCompleted) {
        if (attempt.isCompleted) return@LaunchedEffect
        while (true) {
            delay(1000L)
            elapsedSeconds += 1
            if (attempt.timedMode) {
                remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0L)
                if (remainingSeconds == 0L && !submittedAuto) {
                    submittedAuto = true
                    onSubmit(elapsedSeconds, true)
                    break
                }
            }
            if (elapsedSeconds % 5L == 0L) {
                onUpdateProgress(currentIndex, elapsedSeconds, remainingSeconds)
            }
        }
    }

    val question = questions[currentIndex.coerceIn(0, questions.lastIndex)]
    val existingAnswer = answersById[question.id]
    val qType = QuestionType.entries.firstOrNull { it.name == question.type } ?: QuestionType.MULTIPLE_CHOICE
    val options = remember(question.id) {
        runCatching {
            val arr = JSONArray(question.optionsJson)
            (0 until arr.length()).map { arr.optString(it) }
        }.getOrDefault(emptyList())
    }

    var textDraft by remember(question.id) {
        mutableStateOf(existingAnswer?.selectedAnswer.orEmpty())
    }

    val answeredCount = answersById.count { it.value.selectedAnswer.isNotBlank() }
    val flaggedCount = answersById.count { it.value.isFlagged }
    val progress = (currentIndex + 1).toFloat() / questions.size.toFloat()

    BackHandler {
        onUpdateProgress(currentIndex, elapsedSeconds, remainingSeconds)
        onExit()
    }

    Scaffold(
        modifier = Modifier.safeDrawingPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        onUpdateProgress(currentIndex, elapsedSeconds, remainingSeconds)
                        onExit()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Save & exit")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Question ${currentIndex + 1} of ${questions.size}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "$answeredCount answered · ${question.marks} mark${if (question.marks > 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (attempt.timedMode) {
                            Surface(
                                color = if (remainingSeconds <= 60) MaterialTheme.colorScheme.errorContainer else StatusWarning.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (remainingSeconds <= 60) MaterialTheme.colorScheme.error else Color(0xFFB45309))
                                    Text(
                                        text = formatTimer(remainingSeconds),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (remainingSeconds <= 60) MaterialTheme.colorScheme.error else Color(0xFFB45309),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { showPalette = true }) {
                            Icon(Icons.Rounded.GridView, contentDescription = "Question palette")
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (currentIndex > 0) {
                                currentIndex -= 1
                                onUpdateProgress(currentIndex, elapsedSeconds, remainingSeconds)
                            }
                        },
                        enabled = currentIndex > 0,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quiz_prev_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Prev")
                    }

                    if (currentIndex < questions.lastIndex) {
                        Button(
                            onClick = {
                                currentIndex += 1
                                onUpdateProgress(currentIndex, elapsedSeconds, remainingSeconds)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quiz_next_button")
                        ) {
                            Text("Next")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = { showSubmitConfirm = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quiz_submit_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Submit")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                        Text(
                            text = qType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(50)) {
                        Text(
                            text = question.difficulty.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                val isFlagged = existingAnswer?.isFlagged == true
                IconButton(
                    onClick = {
                        onSaveAnswer(question, existingAnswer?.selectedAnswer ?: textDraft, !isFlagged)
                    },
                    modifier = Modifier.testTag("quiz_flag_button")
                ) {
                    Icon(
                        imageVector = if (isFlagged) Icons.Rounded.Flag else Icons.Rounded.OutlinedFlag,
                        contentDescription = if (isFlagged) "Unflag question" else "Flag question",
                        tint = if (isFlagged) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (question.chapterRef.isNotBlank() || question.topicRef.isNotBlank()) {
                Text(
                    text = listOf(question.chapterRef, question.topicRef).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = question.prompt,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            when (qType) {
                QuestionType.MULTIPLE_CHOICE, QuestionType.TRUE_FALSE -> {
                    val displayedOptions = if (qType == QuestionType.TRUE_FALSE && options.isEmpty()) {
                        listOf("True", "False")
                    } else options

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        displayedOptions.forEachIndexed { idx, opt ->
                            val isSelected = existingAnswer?.selectedAnswer == opt
                            val letter = ('A' + idx).toString()
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) BrandPrimary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSaveAnswer(question, opt, existingAnswer?.isFlagged == true)
                                    }
                                    .testTag("quiz_option_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) BrandPrimary else MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (qType == QuestionType.TRUE_FALSE) opt.first().toString() else letter,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = opt,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                QuestionType.CALCULATION -> {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = {
                            textDraft = it
                            onSaveAnswer(question, it, existingAnswer?.isFlagged == true)
                        },
                        label = { Text("Enter numerical answer") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = {
                            textDraft = it
                            onSaveAnswer(question, it, existingAnswer?.isFlagged == true)
                        },
                        label = {
                            Text(
                                when (qType) {
                                    QuestionType.FILL_BLANK -> "Type the missing term"
                                    QuestionType.STRUCTURED -> "Write your structured response"
                                    else -> "Write your answer"
                                }
                            )
                        },
                        minLines = if (qType == QuestionType.STRUCTURED) 4 else 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (currentIndex == questions.lastIndex) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "You can review flagged or unanswered questions using the grid button above before submitting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showPalette) {
        ModalBottomSheet(onDismissRequest = { showPalette = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Question Navigator", style = MaterialTheme.typography.titleLarge)
                Text(
                    "$answeredCount answered · ${questions.size - answeredCount} remaining · $flaggedCount flagged",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    questions.forEachIndexed { idx, q ->
                        val ans = answersById[q.id]
                        val isAnswered = !ans?.selectedAnswer.isNullOrBlank()
                        val isFlagged = ans?.isFlagged == true
                        val isCurrent = idx == currentIndex
                        val bg = when {
                            isCurrent -> BrandPrimary
                            isFlagged -> StatusWarning.copy(alpha = 0.25f)
                            isAnswered -> StatusSuccess.copy(alpha = 0.2f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val fg = when {
                            isCurrent -> Color.White
                            isFlagged -> Color(0xFF92400E)
                            isAnswered -> StatusSuccess
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .border(
                                    width = if (isCurrent) 2.dp else 0.dp,
                                    color = if (isCurrent) BrandPrimary else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    currentIndex = idx
                                    showPalette = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = fg)
                        }
                    }
                }
                Button(
                    onClick = {
                        showPalette = false
                        showSubmitConfirm = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Submit Assessment")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showSubmitConfirm) {
        val unanswered = questions.size - answeredCount
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("Submit Assessment?") },
            text = {
                Text(
                    if (unanswered > 0)
                        "You still have $unanswered unanswered question(s). Are you sure you want to submit now?"
                    else
                        "All questions are answered. Ready to see your score and grounded explanations?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    onSubmit(elapsedSeconds, false)
                }) { Text("Submit Now") }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) { Text("Keep Reviewing") }
            }
        )
    }
}

private fun formatTimer(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format("%02d:%02d", m, s)
}
