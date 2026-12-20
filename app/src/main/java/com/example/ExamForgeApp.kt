package com.example

import android.app.Application
import com.example.data.ai.AiRepository
import com.example.data.ai.GeminiAiRepository
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.local.ExamForgeDatabase
import com.example.data.network.NetworkMonitor
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.MaterialRepository
import com.example.data.storage.FileStorageManager

class ExamForgeApp : Application() {
    lateinit var database: ExamForgeDatabase
        private set
    lateinit var userPreferences: UserPreferences
        private set
    lateinit var fileStorageManager: FileStorageManager
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    val firestoreSyncRepository: FirestoreSyncRepository by lazy {
        FirestoreSyncRepository(this)
    }
    val aiRepository: AiRepository by lazy {
        GeminiAiRepository()
    }
    val authRepository: AuthRepository by lazy {
        AuthRepository(
            studentDao = database.studentDao(),
            folderDao = database.folderDao(),
            materialDao = database.materialDao(),
            quizDao = database.quizDao(),
            attemptDao = database.attemptDao(),
            syncQueueDao = database.syncQueueDao(),
            userPreferences = userPreferences,
            fileStorageManager = fileStorageManager,
            firestoreSync = firestoreSyncRepository
        )
    }
    val materialRepository: MaterialRepository by lazy {
        MaterialRepository(
            materialDao = database.materialDao(),
            folderDao = database.folderDao(),
            syncQueueDao = database.syncQueueDao(),
            fileStorageManager = fileStorageManager,
            aiRepository = aiRepository
        )
    }
    val assessmentRepository: AssessmentRepository by lazy {
        AssessmentRepository(
            quizDao = database.quizDao(),
            attemptDao = database.attemptDao(),
            materialDao = database.materialDao(),
            syncQueueDao = database.syncQueueDao(),
            aiRepository = aiRepository
        )
    }

    override fun onCreate() {
        super.onCreate()
        // NOTE: Firebase App Check is intentionally initialized in MainActivity.onCreate(intent), NOT here.
        database = ExamForgeDatabase.getInstance(this)
        userPreferences = UserPreferences(this)
        fileStorageManager = FileStorageManager(this)
        networkMonitor = NetworkMonitor(this)
    }
}
