package com.example.data.ai

import com.example.data.local.MaterialEntity
import com.example.data.model.AssessmentScope
import com.example.data.model.Difficulty
import com.example.data.model.ProcessingStage
import com.example.data.model.QuestionType

data class MaterialAnalysisResult(
    val summary: String,
    val chapters: List<String>,
    val topics: List<String>,
    val definitions: List<String>,
    val formulas: List<String>,
    val isSampleAi: Boolean
)

data class GeneratedQuestionDto(
    val type: QuestionType,
    val difficulty: Difficulty,
    val prompt: String,
    val options: List<String>,
    val correctAnswer: String,
    val acceptedKeywords: List<String>,
    val explanation: String,
    val chapterRef: String,
    val topicRef: String,
    val sourceSnippet: String,
    val marks: Int
)

data class QuestionGenerationRequest(
    val title: String,
    val subject: String,
    val materials: List<MaterialEntity>,
    val count: Int,
    val difficulty: Difficulty,
    val questionType: QuestionType,
    val scope: AssessmentScope,
    val scopeDetail: String,
    val missedTopics: List<String> = emptyList()
)

data class GeneratedAssessmentResult(
    val questions: List<GeneratedQuestionDto>,
    val isSampleAi: Boolean,
    val notice: String
)

/**
 * Single AI abstraction for ExamForge.
 * Currently backed by [LocalSampleAiRepository] because Firebase setup was declined.
 * When Firebase is enabled, swap in a FirebaseAiRepository using Firebase AI Logic (Gemini).
 */
interface AiRepository {
    val isLiveAiConnected: Boolean

    suspend fun analyzeMaterial(
        material: MaterialEntity,
        extractedText: String,
        onStage: suspend (ProcessingStage, Float) -> Unit
    ): Result<MaterialAnalysisResult>

    suspend fun generateQuestions(
        request: QuestionGenerationRequest
    ): Result<GeneratedAssessmentResult>
}
