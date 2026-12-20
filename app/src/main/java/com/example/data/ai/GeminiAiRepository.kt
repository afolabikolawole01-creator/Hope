package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.local.MaterialEntity
import com.example.data.model.Difficulty
import com.example.data.model.FileFormat
import com.example.data.model.ProcessingStage
import com.example.data.model.QuestionType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val AI_TAG = "GeminiAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

/**
 * Live Gemini implementation of [AiRepository] powered by Firebase AI Logic (`Firebase.ai`)
 * with App Check attestation, explicit ThinkingLevel configs, streaming structured JSON,
 * multimodal OCR for uploaded note photos, and split-timeout failover.
 */
class GeminiAiRepository : AiRepository {
    override val isLiveAiConnected: Boolean = true

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise study summary grounded strictly in the uploaded material"),
            "extractedText" to Schema.string(description = "Clean key text/OCR transcription if the input was an image or scan"),
            "chapters" to Schema.array(Schema.string(), description = "Identified chapters or major sections"),
            "topics" to Schema.array(Schema.string(), description = "Key topics and subtopics"),
            "definitions" to Schema.array(Schema.string(), description = "Important definitions found in the material"),
            "formulas" to Schema.array(Schema.string(), description = "Formulas, laws, or structured rules found in the material")
        ),
        optionalProperties = listOf("extractedText", "formulas")
    )

    private val questionsSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = QuestionType.concreteTypes.map { it.name },
                            description = "Exact question type enum"
                        ),
                        "difficulty" to Schema.enumeration(
                            values = listOf("EASY", "MEDIUM", "HARD"),
                            description = "Difficulty enum"
                        ),
                        "prompt" to Schema.string(description = "Clear, unambiguous exam question strictly grounded in the material"),
                        "options" to Schema.array(Schema.string(), description = "4 plausible options for MULTIPLE_CHOICE, [True, False] for TRUE_FALSE, empty list otherwise"),
                        "correctAnswer" to Schema.string(description = "Single unambiguous correct answer"),
                        "acceptedKeywords" to Schema.array(Schema.string(), description = "Key grading terms for short-answer or structured questions"),
                        "explanation" to Schema.string(description = "Clear explanation grounded in the uploaded material"),
                        "chapterRef" to Schema.string(description = "Source chapter reference"),
                        "topicRef" to Schema.string(description = "Source topic reference"),
                        "sourceSnippet" to Schema.string(description = "Short supporting quote or fact from the material"),
                        "marks" to Schema.integer(description = "Marks allocated (1-5)")
                    ),
                    optionalProperties = listOf("options", "acceptedKeywords", "chapterRef", "topicRef", "sourceSnippet")
                )
            )
        )
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun questionsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = questionsSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryQuestionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = questionsConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackQuestionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = questionsConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(AI_TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun analyzeMaterial(
        material: MaterialEntity,
        extractedText: String,
        onStage: suspend (ProcessingStage, Float) -> Unit
    ): Result<MaterialAnalysisResult> {
        return try {
            onStage(ProcessingStage.ANALYSING, 0.56f)
            val format = FileFormat.entries.firstOrNull { it.name == material.fileFormat } ?: FileFormat.TXT
            val imageBitmap = if (format.isImage) decodeScaledBitmap(material.localFilePath, maxEdge = 1600) else null

            val promptText = buildString {
                appendLine("You are ExamForge, an expert academic examination coach.")
                appendLine("Analyze ONLY the provided study material. Do NOT invent unrelated facts.")
                appendLine("Material Title: ${material.title}")
                appendLine("Subject: ${material.subject}")
                if (material.chapter.isNotBlank()) appendLine("Chapter hint: ${material.chapter}")
                if (material.topic.isNotBlank()) appendLine("Topic hint: ${material.topic}")
                appendLine("Tasks:")
                appendLine("1. Extract readable text (perform accurate OCR if an image is attached).")
                appendLine("2. Identify chapters/sections and core topics.")
                appendLine("3. Extract important definitions and formulas/rules.")
                appendLine("4. Write a concise, accurate study summary.")
                if (extractedText.isNotBlank() && !extractedText.startsWith("Scanned note image")) {
                    appendLine("\nExtracted Document Content:\n${extractedText.take(20_000)}")
                }
            }

            val inputContent = content {
                if (imageBitmap != null) image(imageBitmap)
                text(promptText)
            }

            onStage(ProcessingStage.IDENTIFYING_TOPICS, 0.78f)
            val jsonString = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty analysis response."))
            }

            onStage(ProcessingStage.PREPARING_ASSESSMENT, 0.92f)
            val obj = JSONObject(jsonString)
            val summary = obj.optString("summary").trim()
                .ifBlank { throw IllegalStateException("Analysis summary missing from Gemini response.") }
            val chapters = obj.optJSONArray("chapters").toStringList()
                .ifEmpty { listOf(material.chapter.ifBlank { "Chapter 1: ${material.subject}" }) }
            val topics = obj.optJSONArray("topics").toStringList()
                .ifEmpty { listOf(material.topic.ifBlank { "${material.subject} Core Concepts" }) }
            val definitions = obj.optJSONArray("definitions").toStringList()
            val formulas = obj.optJSONArray("formulas").toStringList()

            imageBitmap?.recycle()
            Result.success(
                MaterialAnalysisResult(
                    summary = summary,
                    chapters = chapters,
                    topics = topics,
                    definitions = definitions,
                    formulas = formulas,
                    isSampleAi = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "Material analysis timed out", e)
            Result.failure(IllegalStateException("AI analysis timed out. Please retry with a smaller section or better connection."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Material analysis failed", e)
            Result.failure(e)
        }
    }

    override suspend fun generateQuestions(
        request: QuestionGenerationRequest
    ): Result<GeneratedAssessmentResult> {
        return try {
            val safeCount = request.count.coerceIn(1, 50)
            val materialContext = buildString {
                request.materials.forEach { mat ->
                    appendLine("=== MATERIAL: ${mat.title} (Subject: ${mat.subject}, Format: ${mat.fileFormat}) ===")
                    if (mat.summary.isNotBlank()) appendLine("Summary: ${mat.summary}")
                    if (mat.chaptersJson != "[]") appendLine("Chapters: ${mat.chaptersJson}")
                    if (mat.topicsJson != "[]") appendLine("Topics: ${mat.topicsJson}")
                    if (mat.keyDefinitionsJson != "[]") appendLine("Definitions: ${mat.keyDefinitionsJson}")
                    if (mat.keyFormulasJson != "[]") appendLine("Formulas: ${mat.keyFormulasJson}")
                    if (mat.extractedText.isNotBlank()) {
                        appendLine("Content Excerpt:\n${mat.extractedText.take(6_000)}")
                    }
                    appendLine()
                }
            }.take(24_000)

            if (materialContext.isBlank() && request.missedTopics.isEmpty()) {
                return Result.failure(IllegalStateException("No readable study content available to generate questions."))
            }

            val prompt = buildString {
                appendLine("You are ExamForge, a strict academic examination generator.")
                appendLine("Generate EXACTLY $safeCount unique, high-quality, unambiguous questions grounded STRICTLY in the student's uploaded material.")
                appendLine("Subject: ${request.subject}")
                appendLine("Difficulty: ${request.difficulty.name} (if MIXED, balance EASY, MEDIUM, HARD)")
                appendLine("Question type: ${request.questionType.name} (if MIXED, vary across MULTIPLE_CHOICE, TRUE_FALSE, FILL_BLANK, SHORT_ANSWER, STRUCTURED, CALCULATION when formulas exist)")
                appendLine("Assessment scope: ${request.scope.label}")
                if (request.scopeDetail.isNotBlank()) appendLine("Focus chapter/topic: ${request.scopeDetail}")
                if (request.missedTopics.isNotEmpty()) {
                    appendLine("Previously missed topics to prioritize: ${request.missedTopics.joinToString(", ")}")
                }
                appendLine("Rules:")
                appendLine("- Do NOT invent facts contradicting the uploaded material.")
                appendLine("- For MULTIPLE_CHOICE provide exactly 4 plausible options where correctAnswer matches one option verbatim.")
                appendLine("- For TRUE_FALSE provide options [\"True\", \"False\"] and correctAnswer \"True\" or \"False\".")
                appendLine("- For FILL_BLANK, SHORT_ANSWER, STRUCTURED, CALCULATION provide clear acceptedKeywords and concise grounded explanation.")
                appendLine("- Include chapterRef, topicRef, and sourceSnippet for every question.")
                appendLine("\nSTUDY MATERIAL:\n$materialContext")
            }

            val jsonString = runWithFallback(primaryQuestionsModel, fallbackQuestionsModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty quiz response."))
            }

            val validated = parseAndValidateQuestions(jsonString)
            if (validated.isEmpty()) {
                return Result.failure(IllegalStateException("AI response did not contain valid questions. Please try again."))
            }

            Result.success(
                GeneratedAssessmentResult(
                    questions = validated,
                    isSampleAi = false,
                    notice = "Generated by Gemini AI"
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "Question generation timed out", e)
            Result.failure(IllegalStateException("Question generation timed out. Try fewer questions (e.g. 5 or 10) and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Question generation failed", e)
            Result.failure(e)
        }
    }

    fun parseAndValidateQuestions(rawJson: String): List<GeneratedQuestionDto> {
        val root = JSONObject(rawJson)
        val array = root.optJSONArray("questions") ?: return emptyList()
        val results = mutableListOf<GeneratedQuestionDto>()
        val seen = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val prompt = obj.optString("prompt").trim()
            if (prompt.isBlank() || prompt.lowercase() in seen) continue

            val type = QuestionType.entries.firstOrNull { it.name == obj.optString("type") && it != QuestionType.MIXED }
                ?: QuestionType.MULTIPLE_CHOICE
            val difficulty = Difficulty.entries.firstOrNull { it.name == obj.optString("difficulty") && it != Difficulty.MIXED }
                ?: Difficulty.MEDIUM
            var options = obj.optJSONArray("options").toStringList().distinct()
            var correctAnswer = obj.optString("correctAnswer").trim()

            when (type) {
                QuestionType.TRUE_FALSE -> {
                    options = listOf("True", "False")
                    if (correctAnswer.equals("true", ignoreCase = true)) correctAnswer = "True"
                    else if (correctAnswer.equals("false", ignoreCase = true)) correctAnswer = "False"
                    else correctAnswer = "True"
                }
                QuestionType.MULTIPLE_CHOICE -> {
                    if (correctAnswer.isBlank() && options.isNotEmpty()) correctAnswer = options.first()
                    if (correctAnswer.isNotBlank() && options.none { it.equals(correctAnswer, ignoreCase = true) }) {
                        options = listOf(correctAnswer) + options
                    }
                    if (options.size < 2 || correctAnswer.isBlank()) continue
                    options = options.take(4)
                }
                else -> {
                    if (correctAnswer.isBlank()) continue
                }
            }

            val keywords = obj.optJSONArray("acceptedKeywords").toStringList()
                .ifEmpty { listOf(correctAnswer) }
            val explanation = obj.optString("explanation").trim()
                .ifBlank { "Grounded in your uploaded study material." }
            val chapterRef = obj.optString("chapterRef").trim().ifBlank { "General" }
            val topicRef = obj.optString("topicRef").trim().ifBlank { "Core Concepts" }
            val snippet = obj.optString("sourceSnippet").trim()
            val marks = obj.optInt("marks", if (type == QuestionType.STRUCTURED) 3 else 1).coerceIn(1, 10)

            seen.add(prompt.lowercase())
            results.add(
                GeneratedQuestionDto(
                    type = type,
                    difficulty = difficulty,
                    prompt = prompt,
                    options = options,
                    correctAnswer = correctAnswer,
                    acceptedKeywords = keywords,
                    explanation = explanation,
                    chapterRef = chapterRef,
                    topicRef = topicRef,
                    sourceSnippet = snippet,
                    marks = marks
                )
            )
        }
        return results
    }

    private fun decodeScaledBitmap(path: String, maxEdge: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxEdge) {
                sample *= 2
            }
            BitmapFactory.Options().apply { inSampleSize = sample }.let {
                BitmapFactory.decodeFile(path, it)
            }
        }.getOrNull()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it).trim() }.filter { it.isNotBlank() }
    }
}
