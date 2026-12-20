package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "students",
    indices = [Index(value = ["email"], unique = true)]
)
data class StudentEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val email: String,
    val passwordHash: String,
    val passwordSalt: String,
    val photoPath: String? = null,
    val role: String = "STUDENT",
    val institutionId: String? = null,
    val subscriptionTier: String = "FREE",
    val emailVerified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "folders",
    indices = [Index(value = ["userId"])]
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val colorHex: String = "#3157D5",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "materials",
    indices = [Index(value = ["userId"]), Index(value = ["subject"])]
)
data class MaterialEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val subject: String,
    val folderId: String? = null,
    val chapter: String = "",
    val topic: String = "",
    val description: String = "",
    val fileFormat: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val processingStage: String,
    val processingProgress: Float = 0f,
    val errorMessage: String? = null,
    val extractedText: String = "",
    val summary: String = "",
    val chaptersJson: String = "[]",
    val topicsJson: String = "[]",
    val keyDefinitionsJson: String = "[]",
    val keyFormulasJson: String = "[]",
    val isSampleAnalysis: Boolean = true,
    val syncStatus: String = "LOCAL_ONLY",
    val uploadedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "quizzes",
    indices = [Index(value = ["userId"]), Index(value = ["materialId"])]
)
data class QuizEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val subject: String,
    val materialId: String? = null,
    val materialIdsCsv: String = "",
    val questionCount: Int,
    val difficulty: String,
    val questionType: String,
    val scope: String,
    val scopeDetail: String = "",
    val timedMode: Boolean = false,
    val timeLimitMinutes: Int = 15,
    val isSampleGenerated: Boolean = true,
    val isDownloadedOffline: Boolean = true,
    val syncStatus: String = "LOCAL_ONLY",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = QuizEntity::class,
            parentColumns = ["id"],
            childColumns = ["quizId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["quizId"]), Index(value = ["userId"])]
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val quizId: String,
    val userId: String,
    val orderIndex: Int,
    val type: String,
    val difficulty: String,
    val prompt: String,
    val optionsJson: String = "[]",
    val correctAnswer: String,
    val acceptedKeywordsCsv: String = "",
    val explanation: String,
    val chapterRef: String = "",
    val topicRef: String = "",
    val sourceSnippet: String = "",
    val marks: Int = 1
)

@Entity(
    tableName = "attempts",
    foreignKeys = [
        ForeignKey(
            entity = QuizEntity::class,
            parentColumns = ["id"],
            childColumns = ["quizId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["userId"]), Index(value = ["quizId"])]
)
data class AttemptEntity(
    @PrimaryKey val id: String,
    val quizId: String,
    val userId: String,
    val quizTitle: String,
    val subject: String,
    val totalQuestions: Int,
    val correctCount: Int = 0,
    val incorrectCount: Int = 0,
    val unansweredCount: Int = 0,
    val scoreMarks: Int = 0,
    val maxMarks: Int = 0,
    val percentage: Float = 0f,
    val timeSpentSeconds: Long = 0L,
    val remainingSeconds: Long = 0L,
    val timedMode: Boolean = false,
    val currentQuestionIndex: Int = 0,
    val isCompleted: Boolean = false,
    val autoSubmitted: Boolean = false,
    val syncStatus: String = "LOCAL_ONLY",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "answers",
    primaryKeys = ["attemptId", "questionId"],
    foreignKeys = [
        ForeignKey(
            entity = AttemptEntity::class,
            parentColumns = ["id"],
            childColumns = ["attemptId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["attemptId"]), Index(value = ["userId"]), Index(value = ["topicRef"])]
)
data class AnswerEntity(
    val attemptId: String,
    val questionId: String,
    val userId: String,
    val subject: String,
    val topicRef: String,
    val chapterRef: String,
    val selectedAnswer: String = "",
    val isFlagged: Boolean = false,
    val isCorrect: Boolean? = null,
    val marksAwarded: Int = 0,
    val answeredAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_queue",
    indices = [Index(value = ["userId"]), Index(value = ["status"])]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val status: String = "PENDING_SYNC",
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)
