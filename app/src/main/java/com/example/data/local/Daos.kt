package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentDao {
    @Query("SELECT * FROM students WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<StudentEntity?>

    @Query("SELECT * FROM students WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudentEntity?

    @Query("SELECT * FROM students WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getByEmail(email: String): StudentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(student: StudentEntity)

    @Update
    suspend fun update(student: StudentEntity)

    @Query("DELETE FROM students WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE userId = :userId ORDER BY name ASC")
    fun observeFolders(userId: String): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id AND userId = :userId")
    suspend fun delete(id: String, userId: String)

    @Query("DELETE FROM folders WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface MaterialDao {
    @Query("SELECT * FROM materials WHERE userId = :userId ORDER BY uploadedAt DESC")
    fun observeMaterials(userId: String): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE id = :id AND userId = :userId LIMIT 1")
    fun observeMaterial(id: String, userId: String): Flow<MaterialEntity?>

    @Query("SELECT * FROM materials WHERE id = :id AND userId = :userId LIMIT 1")
    suspend fun getMaterial(id: String, userId: String): MaterialEntity?

    @Query("SELECT * FROM materials WHERE userId = :userId")
    suspend fun getMaterialsOnce(userId: String): List<MaterialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(material: MaterialEntity)

    @Update
    suspend fun update(material: MaterialEntity)

    @Query("DELETE FROM materials WHERE id = :id AND userId = :userId")
    suspend fun delete(id: String, userId: String)

    @Query("DELETE FROM materials WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeQuizzes(userId: String): Flow<List<QuizEntity>>

    @Query("SELECT * FROM quizzes WHERE id = :id AND userId = :userId LIMIT 1")
    suspend fun getQuiz(id: String, userId: String): QuizEntity?

    @Query("SELECT * FROM questions WHERE quizId = :quizId AND userId = :userId ORDER BY orderIndex ASC")
    fun observeQuestions(quizId: String, userId: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE quizId = :quizId AND userId = :userId ORDER BY orderIndex ASC")
    suspend fun getQuestionsOnce(quizId: String, userId: String): List<QuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuiz(quiz: QuizEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuestionEntity>)

    @Query("DELETE FROM quizzes WHERE id = :id AND userId = :userId")
    suspend fun deleteQuiz(id: String, userId: String)

    @Query("DELETE FROM quizzes WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface AttemptDao {
    @Query("SELECT * FROM attempts WHERE userId = :userId ORDER BY startedAt DESC")
    fun observeAttempts(userId: String): Flow<List<AttemptEntity>>

    @Query("SELECT * FROM attempts WHERE userId = :userId AND isCompleted = 0 ORDER BY startedAt DESC LIMIT 1")
    fun observeLatestActiveAttempt(userId: String): Flow<AttemptEntity?>

    @Query("SELECT * FROM attempts WHERE id = :attemptId AND userId = :userId LIMIT 1")
    fun observeAttempt(attemptId: String, userId: String): Flow<AttemptEntity?>

    @Query("SELECT * FROM attempts WHERE id = :attemptId AND userId = :userId LIMIT 1")
    suspend fun getAttempt(attemptId: String, userId: String): AttemptEntity?

    @Query("SELECT * FROM answers WHERE attemptId = :attemptId AND userId = :userId")
    fun observeAnswers(attemptId: String, userId: String): Flow<List<AnswerEntity>>

    @Query("SELECT * FROM answers WHERE attemptId = :attemptId AND userId = :userId")
    suspend fun getAnswersOnce(attemptId: String, userId: String): List<AnswerEntity>

    @Query("SELECT * FROM answers WHERE userId = :userId")
    fun observeAllAnswers(userId: String): Flow<List<AnswerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(attempt: AttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswer(answer: AnswerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswers(answers: List<AnswerEntity>)

    @Query("DELETE FROM attempts WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue WHERE userId = :userId AND status = 'PENDING_SYNC' ORDER BY createdAt ASC")
    fun observePending(userId: String): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE userId = :userId AND status = 'PENDING_SYNC' ORDER BY createdAt ASC")
    suspend fun getPendingOnce(userId: String): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_queue WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
