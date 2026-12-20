package com.example.data.repository

import com.example.data.ai.AiRepository
import com.example.data.ai.QuestionGenerationRequest
import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptDao
import com.example.data.local.AttemptEntity
import com.example.data.local.MaterialDao
import com.example.data.local.QuestionEntity
import com.example.data.local.QuizDao
import com.example.data.local.QuizEntity
import com.example.data.local.SyncQueueDao
import com.example.data.local.SyncQueueEntity
import com.example.data.model.AssessmentScope
import com.example.data.model.Difficulty
import com.example.data.model.ProcessingStage
import com.example.data.model.QuestionType
import com.example.data.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

class AssessmentRepository(
    private val quizDao: QuizDao,
    private val attemptDao: AttemptDao,
    private val materialDao: MaterialDao,
    private val syncQueueDao: SyncQueueDao,
    private val aiRepository: AiRepository
) {
    fun observeQuizzes(userId: String): Flow<List<QuizEntity>> = quizDao.observeQuizzes(userId)

    fun observeAttempts(userId: String): Flow<List<AttemptEntity>> = attemptDao.observeAttempts(userId)

    fun observeLatestActiveAttempt(userId: String): Flow<AttemptEntity?> =
        attemptDao.observeLatestActiveAttempt(userId)

    fun observeAttempt(attemptId: String, userId: String): Flow<AttemptEntity?> =
        attemptDao.observeAttempt(attemptId, userId)

    fun observeQuestions(quizId: String, userId: String): Flow<List<QuestionEntity>> =
        quizDao.observeQuestions(quizId, userId)

    fun observeAnswers(attemptId: String, userId: String): Flow<List<AnswerEntity>> =
        attemptDao.observeAnswers(attemptId, userId)

    fun observeAllAnswers(userId: String): Flow<List<AnswerEntity>> =
        attemptDao.observeAllAnswers(userId)

    suspend fun generateAssessment(
        userId: String,
        title: String,
        materialIds: List<String>,
        questionCount: Int,
        difficulty: Difficulty,
        questionType: QuestionType,
        scope: AssessmentScope,
        scopeDetail: String,
        timedMode: Boolean,
        timeLimitMinutes: Int,
        missedTopics: List<String> = emptyList()
    ): Result<AttemptEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val allMaterials = materialDao.getMaterialsOnce(userId)
            val selectedMaterials = if (materialIds.isEmpty()) {
                allMaterials.filter { it.processingStage == ProcessingStage.COMPLETED.name }
            } else {
                allMaterials.filter { it.id in materialIds }
            }

            if (selectedMaterials.isEmpty() && missedTopics.isEmpty()) {
                throw IllegalStateException("Please upload and analyse at least one study material first.")
            }

            val primarySubject = selectedMaterials.firstOrNull()?.subject ?: "Revision"
            val quizTitle = title.trim().ifBlank {
                when (scope) {
                    AssessmentScope.MISSED_TOPICS -> "Missed Topics Practice"
                    AssessmentScope.SPECIFIC_CHAPTER -> "${scopeDetail.ifBlank { primarySubject }} Quiz"
                    AssessmentScope.SPECIFIC_TOPIC -> "${scopeDetail.ifBlank { primarySubject }} Drill"
                    else -> "${selectedMaterials.firstOrNull()?.title ?: primarySubject} Assessment"
                }
            }

            val generated = aiRepository.generateQuestions(
                QuestionGenerationRequest(
                    title = quizTitle,
                    subject = primarySubject,
                    materials = selectedMaterials,
                    count = questionCount,
                    difficulty = difficulty,
                    questionType = questionType,
                    scope = scope,
                    scopeDetail = scopeDetail,
                    missedTopics = missedTopics
                )
            ).getOrThrow()

            val quizId = UUID.randomUUID().toString()
            val quiz = QuizEntity(
                id = quizId,
                userId = userId,
                title = quizTitle,
                subject = primarySubject,
                materialId = selectedMaterials.firstOrNull()?.id,
                materialIdsCsv = selectedMaterials.joinToString(",") { it.id },
                questionCount = generated.questions.size,
                difficulty = difficulty.name,
                questionType = questionType.name,
                scope = scope.name,
                scopeDetail = scopeDetail.trim(),
                timedMode = timedMode,
                timeLimitMinutes = timeLimitMinutes.coerceIn(1, 180),
                isSampleGenerated = generated.isSampleAi,
                isDownloadedOffline = true,
                syncStatus = SyncStatus.PENDING_SYNC.name
            )

            val entities = generated.questions.mapIndexed { idx, dto ->
                QuestionEntity(
                    id = UUID.randomUUID().toString(),
                    quizId = quizId,
                    userId = userId,
                    orderIndex = idx,
                    type = dto.type.name,
                    difficulty = dto.difficulty.name,
                    prompt = dto.prompt,
                    optionsJson = JSONArray(dto.options).toString(),
                    correctAnswer = dto.correctAnswer,
                    acceptedKeywordsCsv = dto.acceptedKeywords.joinToString("|"),
                    explanation = dto.explanation,
                    chapterRef = dto.chapterRef,
                    topicRef = dto.topicRef,
                    sourceSnippet = dto.sourceSnippet,
                    marks = dto.marks
                )
            }

            quizDao.upsertQuiz(quiz)
            quizDao.insertQuestions(entities)
            syncQueueDao.enqueue(
                SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    entityType = "QUIZ",
                    entityId = quizId,
                    action = "CREATE"
                )
            )

            startNewAttempt(userId, quiz, entities)
        }
    }

    suspend fun retakeQuiz(userId: String, quizId: String): Result<AttemptEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val quiz = quizDao.getQuiz(quizId, userId)
                    ?: throw IllegalStateException("Quiz not found.")
                val questions = quizDao.getQuestionsOnce(quizId, userId)
                if (questions.isEmpty()) throw IllegalStateException("This quiz has no questions saved.")
                startNewAttempt(userId, quiz, questions)
            }
        }

    suspend fun practiceMissedQuestionsFromAttempt(userId: String, attemptId: String): Result<AttemptEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val prevAttempt = attemptDao.getAttempt(attemptId, userId)
                    ?: throw IllegalStateException("Previous attempt not found.")
                val prevQuestions = quizDao.getQuestionsOnce(prevAttempt.quizId, userId)
                val prevAnswers = attemptDao.getAnswersOnce(attemptId, userId).associateBy { it.questionId }
                val missed = prevQuestions.filter { q -> prevAnswers[q.id]?.isCorrect != true }

                if (missed.isEmpty()) {
                    throw IllegalStateException("Great job! You didn't miss any questions on that assessment.")
                }

                val quizId = UUID.randomUUID().toString()
                val quiz = QuizEntity(
                    id = quizId,
                    userId = userId,
                    title = "Missed Review: ${prevAttempt.quizTitle}",
                    subject = prevAttempt.subject,
                    materialId = null,
                    questionCount = missed.size,
                    difficulty = Difficulty.MIXED.name,
                    questionType = QuestionType.MIXED.name,
                    scope = AssessmentScope.MISSED_TOPICS.name,
                    scopeDetail = "Missed items review",
                    timedMode = false,
                    timeLimitMinutes = 15,
                    isSampleGenerated = false,
                    isDownloadedOffline = true,
                    syncStatus = SyncStatus.PENDING_SYNC.name
                )
                val cloned = missed.mapIndexed { idx, q ->
                    q.copy(id = UUID.randomUUID().toString(), quizId = quizId, orderIndex = idx)
                }
                quizDao.upsertQuiz(quiz)
                quizDao.insertQuestions(cloned)
                syncQueueDao.enqueue(
                    SyncQueueEntity(
                        id = UUID.randomUUID().toString(),
                        userId = userId,
                        entityType = "QUIZ",
                        entityId = quizId,
                        action = "CREATE"
                    )
                )
                startNewAttempt(userId, quiz, cloned)
            }
        }

    private suspend fun startNewAttempt(
        userId: String,
        quiz: QuizEntity,
        questions: List<QuestionEntity>
    ): AttemptEntity {
        val totalMarks = questions.sumOf { it.marks.coerceAtLeast(1) }
        val attempt = AttemptEntity(
            id = UUID.randomUUID().toString(),
            quizId = quiz.id,
            userId = userId,
            quizTitle = quiz.title,
            subject = quiz.subject,
            totalQuestions = questions.size,
            maxMarks = totalMarks,
            timedMode = quiz.timedMode,
            remainingSeconds = if (quiz.timedMode) quiz.timeLimitMinutes * 60L else 0L,
            syncStatus = SyncStatus.LOCAL_ONLY.name
        )
        attemptDao.upsertAttempt(attempt)
        return attempt
    }

    suspend fun saveAnswer(
        userId: String,
        attemptId: String,
        question: QuestionEntity,
        selectedAnswer: String,
        isFlagged: Boolean
    ) = withContext(Dispatchers.IO) {
        val answer = AnswerEntity(
            attemptId = attemptId,
            questionId = question.id,
            userId = userId,
            subject = question.topicRef.ifBlank { "General" },
            topicRef = question.topicRef.ifBlank { "General" },
            chapterRef = question.chapterRef.ifBlank { "Chapter 1" },
            selectedAnswer = selectedAnswer,
            isFlagged = isFlagged,
            answeredAt = System.currentTimeMillis()
        )
        attemptDao.upsertAnswer(answer)
    }

    suspend fun updateAttemptProgress(
        userId: String,
        attemptId: String,
        currentIndex: Int,
        timeSpentSeconds: Long,
        remainingSeconds: Long
    ) = withContext(Dispatchers.IO) {
        val attempt = attemptDao.getAttempt(attemptId, userId) ?: return@withContext
        if (attempt.isCompleted) return@withContext
        attemptDao.upsertAttempt(
            attempt.copy(
                currentQuestionIndex = currentIndex,
                timeSpentSeconds = timeSpentSeconds,
                remainingSeconds = remainingSeconds
            )
        )
    }

    suspend fun submitAttempt(
        userId: String,
        attemptId: String,
        timeSpentSeconds: Long,
        autoSubmitted: Boolean
    ): Result<AttemptEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val attempt = attemptDao.getAttempt(attemptId, userId)
                ?: throw IllegalStateException("Attempt not found.")
            if (attempt.isCompleted) return@runCatching attempt

            val questions = quizDao.getQuestionsOnce(attempt.quizId, userId)
            val existingAnswers = attemptDao.getAnswersOnce(attemptId, userId).associateBy { it.questionId }

            var correctCount = 0
            var incorrectCount = 0
            var unansweredCount = 0
            var earnedMarks = 0
            var maxMarks = 0

            val gradedAnswers = questions.map { q ->
                val ans = existingAnswers[q.id]
                val userText = ans?.selectedAnswer?.trim().orEmpty()
                val marksForQ = q.marks.coerceAtLeast(1)
                maxMarks += marksForQ

                if (userText.isBlank()) {
                    unansweredCount++
                    AnswerEntity(
                        attemptId = attemptId,
                        questionId = q.id,
                        userId = userId,
                        subject = attempt.subject,
                        topicRef = q.topicRef.ifBlank { "General" },
                        chapterRef = q.chapterRef.ifBlank { "Chapter 1" },
                        selectedAnswer = "",
                        isFlagged = ans?.isFlagged ?: false,
                        isCorrect = false,
                        marksAwarded = 0
                    )
                } else {
                    val isRight = evaluateAnswer(q, userText)
                    if (isRight) {
                        correctCount++
                        earnedMarks += marksForQ
                    } else {
                        incorrectCount++
                    }
                    AnswerEntity(
                        attemptId = attemptId,
                        questionId = q.id,
                        userId = userId,
                        subject = attempt.subject,
                        topicRef = q.topicRef.ifBlank { "General" },
                        chapterRef = q.chapterRef.ifBlank { "Chapter 1" },
                        selectedAnswer = userText,
                        isFlagged = ans?.isFlagged ?: false,
                        isCorrect = isRight,
                        marksAwarded = if (isRight) marksForQ else 0
                    )
                }
            }

            val pct = if (maxMarks > 0) (earnedMarks.toFloat() / maxMarks.toFloat()) * 100f else 0f
            val completed = attempt.copy(
                correctCount = correctCount,
                incorrectCount = incorrectCount,
                unansweredCount = unansweredCount,
                scoreMarks = earnedMarks,
                maxMarks = maxMarks,
                percentage = pct,
                timeSpentSeconds = timeSpentSeconds.coerceAtLeast(1L),
                isCompleted = true,
                autoSubmitted = autoSubmitted,
                syncStatus = SyncStatus.PENDING_SYNC.name,
                completedAt = System.currentTimeMillis()
            )

            attemptDao.upsertAnswers(gradedAnswers)
            attemptDao.upsertAttempt(completed)
            syncQueueDao.enqueue(
                SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    entityType = "ATTEMPT",
                    entityId = attemptId,
                    action = "SUBMIT"
                )
            )
            completed
        }
    }

    suspend fun deleteQuiz(userId: String, quizId: String) = withContext(Dispatchers.IO) {
        quizDao.deleteQuiz(quizId, userId)
    }

    fun evaluateAnswer(question: QuestionEntity, userAnswer: String): Boolean {
        val cleanUser = userAnswer.trim().lowercase().replace(Regex("\\s+"), " ")
        val cleanCorrect = question.correctAnswer.trim().lowercase().replace(Regex("\\s+"), " ")
        if (cleanUser.isBlank()) return false

        val type = QuestionType.entries.firstOrNull { it.name == question.type } ?: QuestionType.MULTIPLE_CHOICE
        return when (type) {
            QuestionType.MULTIPLE_CHOICE, QuestionType.TRUE_FALSE -> cleanUser == cleanCorrect
            QuestionType.FILL_BLANK -> {
                if (cleanUser == cleanCorrect) true
                else {
                    val keywords = question.acceptedKeywordsCsv.split("|")
                        .map { it.trim().lowercase() }.filter { it.isNotBlank() }
                    keywords.any { cleanUser == it || cleanUser.contains(it) }
                }
            }

            QuestionType.CALCULATION -> {
                val uNum = Regex("-?\\d+(?:\\.\\d+)?").find(cleanUser)?.value?.toDoubleOrNull()
                val cNum = Regex("-?\\d+(?:\\.\\d+)?").find(cleanCorrect)?.value?.toDoubleOrNull()
                if (uNum != null && cNum != null) kotlin.math.abs(uNum - cNum) < 0.01
                else cleanUser == cleanCorrect
            }

            QuestionType.SHORT_ANSWER, QuestionType.STRUCTURED -> {
                val keywords = question.acceptedKeywordsCsv.split("|")
                    .map { it.trim().lowercase() }.filter { it.length >= 2 }
                if (keywords.isEmpty()) cleanUser.contains(cleanCorrect)
                else keywords.any { cleanUser.contains(it) }
            }

            QuestionType.MIXED -> cleanUser == cleanCorrect
        }
    }
}
