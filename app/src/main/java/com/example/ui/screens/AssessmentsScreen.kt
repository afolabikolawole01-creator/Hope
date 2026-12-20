package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AttemptEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.QuizEntity
import com.example.data.model.AssessmentScope
import com.example.data.model.Difficulty
import com.example.data.model.ProcessingStage
import com.example.data.model.QuestionType
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssessmentsScreen(
    materials: List<MaterialEntity>,
    quizzes: List<QuizEntity>,
    attempts: List<AttemptEntity>,
    missedTopics: List<String>,
    preselectedMaterialId: String?,
    preselectedTopic: String?,
    openGeneratorOnLaunch: Boolean,
    onGeneratorLaunchConsumed: () -> Unit,
    onGenerateAssessment: (
        title: String,
        materialIds: List<String>,
        questionCount: Int,
        difficulty: Difficulty,
        questionType: QuestionType,
        scope: AssessmentScope,
        scopeDetail: String,
        timedMode: Boolean,
        timeLimitMinutes: Int,
        missedTopics: List<String>
    ) -> Unit,
    onResumeAttempt: (AttemptEntity) -> Unit,
    onOpenAttemptResult: (AttemptEntity) -> Unit,
    onRetakeQuiz: (String) -> Unit,
    onDeleteQuiz: (String) -> Unit,
    onGoToMaterials: () -> Unit
) {
    var showGenerator by remember { mutableStateOf(false) }

    LaunchedEffect(openGeneratorOnLaunch, preselectedMaterialId, preselectedTopic) {
        if (openGeneratorOnLaunch || preselectedMaterialId != null || preselectedTopic != null) {
            showGenerator = true
            onGeneratorLaunchConsumed()
        }
    }

    val pendingAttempts = attempts.filter { !it.isCompleted }
    val completedAttempts = attempts.filter { it.isCompleted }
    val readyMaterials = materials.filter { it.processingStage == ProcessingStage.COMPLETED.name }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showGenerator = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("generate_quiz_fab")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Generate Assessment")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Assessments", style = MaterialTheme.typography.headlineLarge)
                    Button(
                        onClick = { showGenerator = true },
                        modifier = Modifier.testTag("new_assessment_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate")
                    }
                }
            }

            if (pendingAttempts.isNotEmpty()) {
                item { Text("In Progress (Saved Offline)", style = MaterialTheme.typography.titleMedium) }
                items(pendingAttempts, key = { it.id }) { attempt ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onResumeAttempt(attempt) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(attempt.quizTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Question ${attempt.currentQuestionIndex + 1}/${attempt.totalQuestions} · Tap to resume",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }

            if (quizzes.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No assessments generated yet",
                        subtitle = if (readyMaterials.isEmpty())
                            "Upload and analyse a study material first, then generate tailored exam questions."
                        else
                            "Choose your material, difficulty, question types, and timer to start testing yourself.",
                        ctaLabel = if (readyMaterials.isEmpty()) "Go to Materials" else "Generate Assessment",
                        onCtaClick = {
                            if (readyMaterials.isEmpty()) onGoToMaterials() else showGenerator = true
                        },
                        icon = Icons.Rounded.Quiz
                    )
                }
            } else {
                item { Text("Saved Quizzes (${quizzes.size})", style = MaterialTheme.typography.titleMedium) }
                items(quizzes, key = { it.id }) { quiz ->
                    val qTypeLabel = QuestionType.entries.firstOrNull { it.name == quiz.questionType }?.shortLabel ?: quiz.questionType
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BrandPrimary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Quiz, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(quiz.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${quiz.subject} · ${quiz.questionCount} Q · $qTypeLabel · ${quiz.difficulty.lowercase().replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.OfflinePin, contentDescription = "Offline ready", tint = StatusSuccess, modifier = Modifier.size(14.dp))
                                    Text("Offline ready", style = MaterialTheme.typography.labelSmall, color = StatusSuccess)
                                    if (quiz.timedMode) {
                                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(14.dp))
                                        Text("${quiz.timeLimitMinutes} min", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                                    }
                                }
                            }
                            IconButton(onClick = { onRetakeQuiz(quiz.id) }) {
                                Icon(Icons.Rounded.Replay, contentDescription = "Take quiz", tint = BrandPrimary)
                            }
                            IconButton(onClick = { onDeleteQuiz(quiz.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete quiz", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (completedAttempts.isNotEmpty()) {
                item { Text("Completed History", style = MaterialTheme.typography.titleMedium) }
                items(completedAttempts.take(10), key = { it.id }) { attempt ->
                    val scoreColor = when {
                        attempt.percentage >= 80f -> StatusSuccess
                        attempt.percentage >= 55f -> StatusWarning
                        else -> MaterialTheme.colorScheme.error
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAttemptResult(attempt) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "${attempt.percentage.toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = scoreColor,
                                fontWeight = FontWeight.Bold
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(attempt.quizTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${attempt.correctCount}/${attempt.totalQuestions} correct · ${attempt.timeSpentSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Review", style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showGenerator) {
        var title by remember { mutableStateOf(preselectedTopic?.let { "$it Practice" }.orEmpty()) }
        var selectedCount by remember { mutableIntStateOf(10) }
        var selectedDifficulty by remember { mutableStateOf(Difficulty.MIXED) }
        var selectedType by remember { mutableStateOf(QuestionType.MIXED) }
        var selectedScope by remember {
            mutableStateOf(
                if (preselectedTopic != null) AssessmentScope.SPECIFIC_TOPIC
                else AssessmentScope.ENTIRE_DOCUMENT
            )
        }
        var scopeDetail by remember { mutableStateOf(preselectedTopic.orEmpty()) }
        var timedMode by remember { mutableStateOf(false) }
        var timeMinutes by remember { mutableIntStateOf(15) }
        var selectedMatIds by remember {
            mutableStateOf(
                if (preselectedMaterialId != null) setOf(preselectedMaterialId)
                else readyMaterials.take(1).map { it.id }.toSet()
            )
        }

        ModalBottomSheet(
            onDismissRequest = { showGenerator = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Generate AI Assessment", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Assessment Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Select Study Material", style = MaterialTheme.typography.labelLarge)
                if (readyMaterials.isEmpty()) {
                    Text(
                        "No analysed materials available yet. Upload a document in Materials first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        readyMaterials.forEach { mat ->
                            val isSelected = mat.id in selectedMatIds
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedMatIds = if (isSelected && selectedMatIds.size > 1) selectedMatIds - mat.id
                                    else selectedMatIds + mat.id
                                },
                                label = { Text(mat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                Text("Number of Questions", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 20, 30, 50).forEach { count ->
                        FilterChip(
                            selected = selectedCount == count,
                            onClick = { selectedCount = count },
                            label = { Text("$count") }
                        )
                    }
                }

                Text("Difficulty", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { diff ->
                        FilterChip(
                            selected = selectedDifficulty == diff,
                            onClick = { selectedDifficulty = diff },
                            label = { Text(diff.label) }
                        )
                    }
                }

                Text("Question Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuestionType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.shortLabel) }
                        )
                    }
                }

                Text("Assessment Scope", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssessmentScope.entries.forEach { scope ->
                        FilterChip(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                            label = { Text(scope.label) }
                        )
                    }
                }

                if (selectedScope == AssessmentScope.SPECIFIC_CHAPTER || selectedScope == AssessmentScope.SPECIFIC_TOPIC) {
                    OutlinedTextField(
                        value = scopeDetail,
                        onValueChange = { scopeDetail = it },
                        label = {
                            Text(if (selectedScope == AssessmentScope.SPECIFIC_CHAPTER) "Chapter name" else "Topic name")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Timed Exam Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (timedMode) "Auto-submits after $timeMinutes min" else "Untimed practice mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = timedMode, onCheckedChange = { timedMode = it })
                }

                if (timedMode) {
                    Slider(
                        value = timeMinutes.toFloat(),
                        onValueChange = { timeMinutes = it.toInt() },
                        valueRange = 5f..90f
                    )
                }

                Button(
                    onClick = {
                        showGenerator = false
                        onGenerateAssessment(
                            title,
                            selectedMatIds.toList(),
                            selectedCount,
                            selectedDifficulty,
                            selectedType,
                            selectedScope,
                            scopeDetail,
                            timedMode,
                            timeMinutes,
                            if (selectedScope == AssessmentScope.MISSED_TOPICS) missedTopics else emptyList()
                        )
                    },
                    enabled = readyMaterials.isNotEmpty() || (selectedScope == AssessmentScope.MISSED_TOPICS && missedTopics.isNotEmpty()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_generate_quiz_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate $selectedCount Questions")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
