package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.AttemptEntity
import com.example.data.local.FolderEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuizEntity
import com.example.data.local.StudentEntity
import com.example.data.preferences.AppPreferencesState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Cloud Firestore synchronization repository aligned 1:1 with firestore.rules and
 * firebase-blueprint.json. Always uses the provisioned named database ID.
 */
class FirestoreSyncRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    suspend fun upsertProfile(student: StudentEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "users/${student.id}"
        try {
            val uid = requireUserId()
            require(uid == student.id) { "User ID mismatch" }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to student.fullName.take(100).ifBlank { "Student" },
                    "email" to student.email.take(200).ifBlank { "student@examforge.app" },
                    "photoUrl" to student.photoPath?.takeIf { it.startsWith("http") }?.take(1000),
                    "role" to "STUDENT",
                    "subscriptionTier" to "FREE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val update = mapOf(
                    "fullName" to student.fullName.take(100).ifBlank { "Student" },
                    "email" to student.email.take(200).ifBlank { "student@examforge.app" },
                    "photoUrl" to student.photoPath?.takeIf { it.startsWith("http") }?.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushFolder(folder: FolderEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "users/${folder.userId}/folders/${folder.id}"
        try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("folders").document(folder.id)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to folder.name.take(80).ifBlank { "General" },
                        "colorHex" to folder.colorHex.take(16).ifBlank { "#3157D5" },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to folder.name.take(80).ifBlank { "General" },
                        "colorHex" to folder.colorHex.take(16).ifBlank { "#3157D5" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(folderId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid/folders/$folderId"
        try {
            db.collection("users").document(uid).collection("folders").document(folderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushMaterial(material: MaterialEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "users/${material.userId}/materials/${material.id}"
        try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("materials").document(material.id)
            val chapters = parseStringList(material.chaptersJson).take(30)
            val topics = parseStringList(material.topicsJson).take(40)
            val definitions = parseStringList(material.keyDefinitionsJson).take(40)
            val formulas = parseStringList(material.keyFormulasJson).take(40)
            val safeSize = material.fileSizeBytes.coerceIn(0L, 26_214_400L)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to material.title.take(200).ifBlank { "Study Note" },
                    "subject" to material.subject.take(100).ifBlank { "General" },
                    "folderId" to material.folderId?.takeIf { it.isNotBlank() }?.take(128),
                    "chapter" to material.chapter.take(120),
                    "topic" to material.topic.take(120),
                    "description" to material.description.take(1000),
                    "fileFormat" to material.fileFormat,
                    "fileSizeBytes" to safeSize,
                    "processingStage" to material.processingStage,
                    "summary" to material.summary.take(4000),
                    "chapters" to chapters,
                    "topics" to topics,
                    "keyDefinitions" to definitions,
                    "keyFormulas" to formulas,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val update = mapOf(
                    "title" to material.title.take(200).ifBlank { "Study Note" },
                    "subject" to material.subject.take(100).ifBlank { "General" },
                    "folderId" to material.folderId?.takeIf { it.isNotBlank() }?.take(128),
                    "chapter" to material.chapter.take(120),
                    "topic" to material.topic.take(120),
                    "description" to material.description.take(1000),
                    "processingStage" to material.processingStage,
                    "summary" to material.summary.take(4000),
                    "chapters" to chapters,
                    "topics" to topics,
                    "keyDefinitions" to definitions,
                    "keyFormulas" to formulas,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMaterial(materialId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid/materials/$materialId"
        try {
            db.collection("users").document(uid).collection("materials").document(materialId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushQuizWithQuestions(quiz: QuizEntity, questions: List<QuestionEntity>): Result<Unit> =
        withContext(Dispatchers.IO) {
            val path = "users/${quiz.userId}/quizzes/${quiz.id}"
            try {
                val uid = requireUserId()
                val quizRef = db.collection("users").document(uid).collection("quizzes").document(quiz.id)
                val existingQuiz = quizRef.get().await()
                if (!existingQuiz.exists()) {
                    val payload = mapOf(
                        "userId" to uid,
                        "title" to quiz.title.take(200).ifBlank { "Assessment" },
                        "subject" to quiz.subject.take(100).ifBlank { "General" },
                        "materialId" to quiz.materialId?.takeIf { it.isNotBlank() }?.take(128),
                        "questionCount" to quiz.questionCount.coerceIn(1, 50),
                        "difficulty" to quiz.difficulty,
                        "questionType" to quiz.questionType,
                        "scope" to quiz.scope,
                        "scopeDetail" to quiz.scopeDetail.take(200),
                        "timedMode" to quiz.timedMode,
                        "timeLimitMinutes" to quiz.timeLimitMinutes.coerceIn(1, 180),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    quizRef.set(payload).await()

                    val batch = db.batch()
                    questions.forEach { q ->
                        val qRef = quizRef.collection("questions").document(q.id)
                        val options = parseStringList(q.optionsJson).take(10)
                        val keywords = q.acceptedKeywordsCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }.take(15)
                        val qPayload = mapOf(
                            "userId" to uid,
                            "orderIndex" to q.orderIndex.coerceIn(0, 500),
                            "type" to q.type,
                            "difficulty" to q.difficulty,
                            "prompt" to q.prompt.take(2000).ifBlank { "Question" },
                            "options" to options,
                            "correctAnswer" to q.correctAnswer.take(1000).ifBlank { "N/A" },
                            "acceptedKeywords" to keywords,
                            "explanation" to q.explanation.take(3000).ifBlank { "Grounded in your study material." },
                            "chapterRef" to q.chapterRef.take(150),
                            "topicRef" to q.topicRef.take(150),
                            "sourceSnippet" to q.sourceSnippet.take(1000),
                            "marks" to q.marks.coerceIn(1, 20),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(qRef, qPayload)
                    }
                    batch.commit().await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        }

    suspend fun pushAttempt(attempt: AttemptEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "users/${attempt.userId}/attempts/${attempt.id}"
        try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("attempts").document(attempt.id)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "quizId" to attempt.quizId.take(128),
                    "quizTitle" to attempt.quizTitle.take(200).ifBlank { "Assessment" },
                    "subject" to attempt.subject.take(100).ifBlank { "General" },
                    "totalQuestions" to attempt.totalQuestions.coerceIn(0, 100),
                    "correctCount" to attempt.correctCount.coerceIn(0, 100),
                    "incorrectCount" to attempt.incorrectCount.coerceIn(0, 100),
                    "unansweredCount" to attempt.unansweredCount.coerceIn(0, 100),
                    "scoreMarks" to attempt.scoreMarks.coerceIn(0, 1000),
                    "maxMarks" to attempt.maxMarks.coerceIn(0, 1000),
                    "percentage" to attempt.percentage.toDouble().coerceIn(0.0, 100.0),
                    "timeSpentSeconds" to attempt.timeSpentSeconds.coerceIn(0L, 86_400L),
                    "timedMode" to attempt.timedMode,
                    "completed" to attempt.isCompleted,
                    "autoSubmitted" to attempt.autoSubmitted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "completedAt" to if (attempt.isCompleted) FieldValue.serverTimestamp() else null
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val alreadyCompleted = existing.getBoolean("completed") == true
                if (!alreadyCompleted) {
                    val update = mapOf(
                        "correctCount" to attempt.correctCount.coerceIn(0, 100),
                        "incorrectCount" to attempt.incorrectCount.coerceIn(0, 100),
                        "unansweredCount" to attempt.unansweredCount.coerceIn(0, 100),
                        "scoreMarks" to attempt.scoreMarks.coerceIn(0, 1000),
                        "maxMarks" to attempt.maxMarks.coerceIn(0, 1000),
                        "percentage" to attempt.percentage.toDouble().coerceIn(0.0, 100.0),
                        "timeSpentSeconds" to attempt.timeSpentSeconds.coerceIn(0L, 86_400L),
                        "completed" to attempt.isCompleted,
                        "autoSubmitted" to attempt.autoSubmitted,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "completedAt" to if (attempt.isCompleted) FieldValue.serverTimestamp() else null
                    ).filterValues { it != null }
                    docRef.update(update).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSettings(prefs: AppPreferencesState): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid/settings/preferences"
        try {
            val payload = mapOf(
                "userId" to uid,
                "themeMode" to prefs.themeMode.name,
                "notificationsEnabled" to prefs.notificationsEnabled,
                "languageCode" to prefs.languageCode.take(10),
                "defaultQuestionCount" to if (prefs.defaultQuestionCount in listOf(5, 10, 20, 30, 50)) prefs.defaultQuestionCount else 10,
                "defaultTimedMinutes" to prefs.defaultTimedMinutes.coerceIn(1, 180),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("settings").document("preferences")
                .set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteMaterials(userId: String): Result<List<MaterialEntity>> = withContext(Dispatchers.IO) {
        val path = "users/$userId/materials"
        try {
            val snap = db.collection("users").document(userId).collection("materials").get().await()
            val list = snap.documents.mapNotNull { doc -> doc.toMaterialEntity(userId) }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllCloudUserData(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "users/$userId"
        try {
            val userRef = db.collection("users").document(userId)
            val subCollections = listOf("folders", "materials", "attempts", "settings")
            for (sub in subCollections) {
                val snap = userRef.collection(sub).get().await()
                snap.documents.forEach { it.reference.delete().await() }
            }
            val quizzesSnap = userRef.collection("quizzes").get().await()
            for (quizDoc in quizzesSnap.documents) {
                val qSnap = quizDoc.reference.collection("questions").get().await()
                qSnap.documents.forEach { it.reference.delete().await() }
                quizDoc.reference.delete().await()
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toMaterialEntity(userId: String): MaterialEntity? {
        val data = data ?: return null
        val title = data["title"] as? String ?: return null
        val subject = data["subject"] as? String ?: "General"
        val format = data["fileFormat"] as? String ?: "PDF"
        val sizeBytes = (data["fileSizeBytes"] as? Number)?.toLong() ?: 0L
        val stage = data["processingStage"] as? String ?: "COMPLETED"
        val summary = data["summary"] as? String ?: ""
        val chapters = (data["chapters"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val topics = (data["topics"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val defs = (data["keyDefinitions"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val formulas = (data["keyFormulas"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val createdTs = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return MaterialEntity(
            id = id,
            userId = userId,
            title = title,
            subject = subject,
            folderId = data["folderId"] as? String,
            chapter = data["chapter"] as? String ?: "",
            topic = data["topic"] as? String ?: "",
            description = data["description"] as? String ?: "",
            fileFormat = format,
            localFilePath = "",
            fileSizeBytes = sizeBytes,
            processingStage = stage,
            processingProgress = if (stage == "COMPLETED") 1f else 0f,
            summary = summary,
            chaptersJson = JSONArray(chapters).toString(),
            topicsJson = JSONArray(topics).toString(),
            keyDefinitionsJson = JSONArray(defs).toString(),
            keyFormulasJson = JSONArray(formulas).toString(),
            isSampleAnalysis = false,
            syncStatus = "SYNCED",
            uploadedAt = createdTs?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedTs?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    private fun parseStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
}
