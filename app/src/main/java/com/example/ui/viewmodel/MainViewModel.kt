package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ExamForgeApp
import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity
import com.example.data.local.FolderEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuizEntity
import com.example.data.local.StudentEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.model.AssessmentScope
import com.example.data.model.Difficulty
import com.example.data.model.FileFormat
import com.example.data.model.QuestionType
import com.example.data.model.ThemeMode
import com.example.data.preferences.AppPreferencesState
import com.example.data.repository.AnalyticsCalculator
import com.example.data.repository.AnalyticsSnapshot
import com.example.data.sync.SyncScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ActionBanner {
    data class Info(val message: String) : ActionBanner
    data class Success(val message: String) : ActionBanner
    data class Error(val message: String) : ActionBanner
}

class MainViewModel(
    private val app: ExamForgeApp,
    val userId: String
) : ViewModel() {

    val student: StateFlow<StudentEntity?> = app.authRepository.observeStudent(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val materials: StateFlow<List<MaterialEntity>> = app.materialRepository.observeMaterials(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = app.materialRepository.observeFolders(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val quizzes: StateFlow<List<QuizEntity>> = app.assessmentRepository.observeQuizzes(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attempts: StateFlow<List<AttemptEntity>> = app.assessmentRepository.observeAttempts(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestActiveAttempt: StateFlow<AttemptEntity?> =
        app.assessmentRepository.observeLatestActiveAttempt(userId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allAnswers: StateFlow<List<AnswerEntity>> = app.assessmentRepository.observeAllAnswers(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val analytics: StateFlow<AnalyticsSnapshot> = combine(attempts, allAnswers) { att, ans ->
        AnalyticsCalculator.compute(att, ans)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyticsSnapshot())

    val pendingSyncItems: StateFlow<List<SyncQueueEntity>> = app.database.syncQueueDao()
        .observePending(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<AppPreferencesState> = app.userPreferences.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    val isOnline: StateFlow<Boolean> = app.networkMonitor.isOnline

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow("")
    val busyLabel: StateFlow<String> = _busyLabel.asStateFlow()

    private val _banner = MutableStateFlow<ActionBanner?>(null)
    val banner: StateFlow<ActionBanner?> = _banner.asStateFlow()

    init {
        viewModelScope.launch {
            val current = Firebase.auth.currentUser
            if (current != null && current.uid == userId) {
                runCatching { app.authRepository.syncSignedInGoogleUser(current) }
            }
            refreshStorageUsage()
            if (app.networkMonitor.isOnline.value) {
                SyncScheduler.enqueueWhenConnected(app)
            }
        }
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun showError(message: String) {
        _banner.value = ActionBanner.Error(message)
    }

    fun showInfo(message: String) {
        _banner.value = ActionBanner.Info(message)
    }

    fun refreshStorageUsage() {
        viewModelScope.launch {
            _storageBytes.value = withContext(Dispatchers.IO) {
                app.fileStorageManager.computeUserStorageBytes(userId)
            }
        }
    }

    fun formatBytes(bytes: Long): String = app.fileStorageManager.formatBytes(bytes)

    fun createCameraCaptureFile() = app.fileStorageManager.createCameraCaptureFile()

    fun observeAttempt(attemptId: String): Flow<AttemptEntity?> =
        app.assessmentRepository.observeAttempt(attemptId, userId)

    fun observeQuestions(quizId: String): Flow<List<QuestionEntity>> =
        app.assessmentRepository.observeQuestions(quizId, userId)

    fun observeAnswers(attemptId: String): Flow<List<AnswerEntity>> =
        app.assessmentRepository.observeAnswers(attemptId, userId)

    fun createFolder(name: String, colorHex: String) {
        viewModelScope.launch {
            app.materialRepository.createFolder(userId, name, colorHex)
                .onSuccess {
                    _banner.value = ActionBanner.Success("Folder \"${it.name}\" created.")
                    runCatching { app.firestoreSyncRepository.pushFolder(it) }
                }
                .onFailure {
                    _banner.value = ActionBanner.Error(it.localizedMessage ?: "Failed to create folder.")
                }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            app.materialRepository.deleteFolder(userId, folderId)
            runCatching { app.firestoreSyncRepository.deleteFolder(folderId) }
        }
    }

    fun uploadMaterial(
        uri: Uri,
        title: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?,
        overrideFormat: FileFormat? = null,
        onComplete: ((MaterialEntity) -> Unit)? = null
    ) {
        if (!isOnline.value) {
            _banner.value = ActionBanner.Error(
                "An internet connection is required for Gemini AI document analysis. Connect and try again."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Uploading & analysing with Gemini AI…"
            try {
                val result = app.materialRepository.uploadAndAnalyzeMaterial(
                    userId = userId,
                    uri = uri,
                    titleOverride = title,
                    subject = subject,
                    chapter = chapter,
                    topic = topic,
                    description = description,
                    folderId = folderId,
                    overrideFormat = overrideFormat
                )
                result.onSuccess { mat ->
                    refreshStorageUsage()
                    SyncScheduler.enqueueWhenConnected(app)
                    _banner.value = ActionBanner.Success("\"${mat.title}\" analysed and ready for quizzes!")
                    onComplete?.invoke(mat)
                }.onFailure { err ->
                    refreshStorageUsage()
                    _banner.value = ActionBanner.Error(
                        err.localizedMessage ?: "Could not process the material. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun retryMaterialAnalysis(materialId: String) {
        if (!isOnline.value) {
            _banner.value = ActionBanner.Error("Connect to the internet to retry Gemini AI analysis.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Retrying AI analysis…"
            try {
                app.materialRepository.retryAnalysis(userId, materialId)
                    .onSuccess {
                        SyncScheduler.enqueueWhenConnected(app)
                        _banner.value = ActionBanner.Success("Analysis completed successfully.")
                    }
                    .onFailure {
                        _banner.value = ActionBanner.Error(it.localizedMessage ?: "Retry failed.")
                    }
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun renameAndOrganizeMaterial(
        materialId: String,
        title: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?
    ) {
        viewModelScope.launch {
            app.materialRepository.renameAndOrganize(
                userId, materialId, title, subject, chapter, topic, description, folderId
            ).onSuccess {
                _banner.value = ActionBanner.Success("Material details updated.")
                SyncScheduler.enqueueWhenConnected(app)
            }.onFailure {
                _banner.value = ActionBanner.Error(it.localizedMessage ?: "Update failed.")
            }
        }
    }

    fun deleteMaterial(materialId: String) {
        viewModelScope.launch {
            app.materialRepository.deleteMaterial(userId, materialId)
                .onSuccess {
                    refreshStorageUsage()
                    SyncScheduler.enqueueWhenConnected(app)
                    _banner.value = ActionBanner.Success("Material deleted.")
                }
                .onFailure {
                    _banner.value = ActionBanner.Error(it.localizedMessage ?: "Failed to delete material.")
                }
        }
    }

    fun generateAssessment(
        title: String,
        materialIds: List<String>,
        questionCount: Int,
        difficulty: Difficulty,
        questionType: QuestionType,
        scope: AssessmentScope,
        scopeDetail: String,
        timedMode: Boolean,
        timeLimitMinutes: Int,
        missedTopics: List<String> = emptyList(),
        onStarted: (AttemptEntity) -> Unit
    ) {
        if (!isOnline.value) {
            _banner.value = ActionBanner.Error(
                "AI quiz generation requires an internet connection. You can still take saved quizzes offline."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Generating $questionCount questions with Gemini AI…"
            try {
                app.assessmentRepository.generateAssessment(
                    userId = userId,
                    title = title,
                    materialIds = materialIds,
                    questionCount = questionCount,
                    difficulty = difficulty,
                    questionType = questionType,
                    scope = scope,
                    scopeDetail = scopeDetail,
                    timedMode = timedMode,
                    timeLimitMinutes = timeLimitMinutes,
                    missedTopics = missedTopics
                ).onSuccess { attempt ->
                    SyncScheduler.enqueueWhenConnected(app)
                    onStarted(attempt)
                }.onFailure { err ->
                    _banner.value = ActionBanner.Error(
                        err.localizedMessage ?: "Failed to generate assessment."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun retakeQuiz(quizId: String, onStarted: (AttemptEntity) -> Unit) {
        viewModelScope.launch {
            app.assessmentRepository.retakeQuiz(userId, quizId)
                .onSuccess(onStarted)
                .onFailure { _banner.value = ActionBanner.Error(it.localizedMessage ?: "Could not start retake.") }
        }
    }

    fun practiceMissedFromAttempt(attemptId: String, onStarted: (AttemptEntity) -> Unit) {
        viewModelScope.launch {
            app.assessmentRepository.practiceMissedQuestionsFromAttempt(userId, attemptId)
                .onSuccess(onStarted)
                .onFailure { _banner.value = ActionBanner.Info(it.localizedMessage ?: "No missed questions found.") }
        }
    }

    fun deleteQuiz(quizId: String) {
        viewModelScope.launch {
            app.assessmentRepository.deleteQuiz(userId, quizId)
            _banner.value = ActionBanner.Success("Assessment removed.")
        }
    }

    fun saveAnswer(
        attemptId: String,
        question: QuestionEntity,
        selectedAnswer: String,
        isFlagged: Boolean
    ) {
        viewModelScope.launch {
            app.assessmentRepository.saveAnswer(userId, attemptId, question, selectedAnswer, isFlagged)
        }
    }

    fun updateAttemptProgress(
        attemptId: String,
        currentIndex: Int,
        timeSpentSeconds: Long,
        remainingSeconds: Long
    ) {
        viewModelScope.launch {
            app.assessmentRepository.updateAttemptProgress(
                userId, attemptId, currentIndex, timeSpentSeconds, remainingSeconds
            )
        }
    }

    fun submitAttempt(
        attemptId: String,
        timeSpentSeconds: Long,
        autoSubmitted: Boolean,
        onSubmitted: (AttemptEntity) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Grading assessment…"
            try {
                app.assessmentRepository.submitAttempt(userId, attemptId, timeSpentSeconds, autoSubmitted)
                    .onSuccess { completed ->
                        SyncScheduler.enqueueWhenConnected(app)
                        onSubmitted(completed)
                    }
                    .onFailure { err ->
                        _banner.value = ActionBanner.Error(err.localizedMessage ?: "Failed to submit assessment.")
                    }
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun updateFullName(newName: String) {
        viewModelScope.launch {
            app.authRepository.updateFullName(userId, newName)
                .onSuccess { _banner.value = ActionBanner.Success("Profile name updated.") }
                .onFailure { _banner.value = ActionBanner.Error(it.localizedMessage ?: "Failed to update name.") }
        }
    }

    fun updateProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            app.authRepository.updateProfilePhoto(userId, uri)
                .onSuccess {
                    refreshStorageUsage()
                    _banner.value = ActionBanner.Success("Profile photo updated.")
                }
                .onFailure { _banner.value = ActionBanner.Error(it.localizedMessage ?: "Could not update photo.") }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            app.userPreferences.setThemeMode(mode)
            SyncScheduler.enqueueWhenConnected(app)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.userPreferences.setNotificationsEnabled(enabled)
            SyncScheduler.enqueueWhenConnected(app)
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            app.userPreferences.setLanguage(code)
            SyncScheduler.enqueueWhenConnected(app)
        }
    }

    fun triggerSyncNow() {
        if (!isOnline.value) {
            _banner.value = ActionBanner.Info("You're offline. Changes will sync automatically when connected.")
            return
        }
        SyncScheduler.enqueueWhenConnected(app)
        _banner.value = ActionBanner.Success("Cloud sync started.")
    }

    fun deleteAccount(onComplete: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Deleting account data…"
            try {
                app.authRepository.deleteAccountData(userId)
                    .onSuccess { onComplete() }
                    .onFailure { _banner.value = ActionBanner.Error(it.localizedMessage ?: "Failed to delete account data.") }
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    class Factory(private val context: Context, private val userId: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val app = context.applicationContext as ExamForgeApp
            return MainViewModel(app, userId) as T
        }
    }
}
