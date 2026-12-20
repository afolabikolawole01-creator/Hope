package com.example.data.repository

import android.net.Uri
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.local.AttemptDao
import com.example.data.local.FolderDao
import com.example.data.local.MaterialDao
import com.example.data.local.QuizDao
import com.example.data.local.StudentDao
import com.example.data.local.StudentEntity
import com.example.data.local.SyncQueueDao
import com.example.data.preferences.UserPreferences
import com.example.data.storage.FileStorageManager
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Manages the signed-in Google student's local Room profile cache and Cloud Firestore profile sync.
 * Authentication itself is handled exclusively via Jetpack Credential Manager in the UI layer.
 */
class AuthRepository(
    private val studentDao: StudentDao,
    private val folderDao: FolderDao,
    private val materialDao: MaterialDao,
    private val quizDao: QuizDao,
    private val attemptDao: AttemptDao,
    private val syncQueueDao: SyncQueueDao,
    private val userPreferences: UserPreferences,
    private val fileStorageManager: FileStorageManager,
    private val firestoreSync: FirestoreSyncRepository
) {
    fun observeStudent(userId: String): Flow<StudentEntity?> = studentDao.observeById(userId)

    suspend fun syncSignedInGoogleUser(user: FirebaseUser): StudentEntity = withContext(Dispatchers.IO) {
        val existing = studentDao.getById(user.uid)
        val displayName = existing?.fullName?.takeIf { it.isNotBlank() }
            ?: user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')
            ?: "Student"
        val email = user.email.orEmpty().ifBlank { existing?.email.orEmpty() }
        val photo = existing?.photoPath ?: user.photoUrl?.toString()

        val student = StudentEntity(
            id = user.uid,
            fullName = displayName,
            email = email,
            passwordHash = "",
            passwordSalt = "",
            photoPath = photo,
            emailVerified = user.isEmailVerified,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        if (existing == null) {
            runCatching { studentDao.insert(student) }.onFailure { studentDao.update(student) }
        } else {
            studentDao.update(student)
        }
        userPreferences.setActiveSession(user.uid, remember = true)
        firestoreSync.upsertProfile(student)
        student
    }

    suspend fun updateFullName(userId: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = newName.trim()
            if (clean.length < 2) throw IllegalArgumentException("Name must be at least 2 characters.")
            val student = studentDao.getById(userId) ?: throw IllegalStateException("Profile not found.")
            val updated = student.copy(fullName = clean, updatedAt = System.currentTimeMillis())
            studentDao.update(updated)
            firestoreSync.upsertProfile(updated)
            Unit
        }
    }

    suspend fun updateProfilePhoto(userId: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val student = studentDao.getById(userId) ?: throw IllegalStateException("Profile not found.")
            val path = fileStorageManager.saveProfilePhoto(userId, uri).getOrThrow()
            student.photoPath?.takeIf { !it.startsWith("http") }?.let { old -> fileStorageManager.deleteFile(old) }
            val updated = student.copy(photoPath = path, updatedAt = System.currentTimeMillis())
            studentDao.update(updated)
            path
        }
    }

    suspend fun deleteAccountData(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            firestoreSync.deleteAllCloudUserData(userId)
            attemptDao.deleteAllForUser(userId)
            quizDao.deleteAllForUser(userId)
            materialDao.deleteAllForUser(userId)
            folderDao.deleteAllForUser(userId)
            syncQueueDao.deleteAllForUser(userId)
            fileStorageManager.deleteAllUserFiles(userId)
            studentDao.deleteById(userId)
            userPreferences.clearSession()
        }
    }
}
