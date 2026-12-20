package com.example.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.local.ExamForgeDatabase
import com.example.data.model.SyncStatus
import com.example.data.preferences.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.first

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val user = Firebase.auth.currentUser ?: return Result.success()
            val uid = user.uid
            val db = ExamForgeDatabase.getInstance(applicationContext)
            val prefs = UserPreferences(applicationContext)
            val firestoreSync = FirestoreSyncRepository(applicationContext)

            val pending = db.syncQueueDao().getPendingOnce(uid)
            for (item in pending) {
                val synced = when (item.entityType) {
                    "FOLDER" -> {
                        val folder = db.folderDao().observeFolders(uid).first().firstOrNull { it.id == item.entityId }
                        if (folder == null) true else firestoreSync.pushFolder(folder).isSuccess
                    }
                    "MATERIAL" -> {
                        val mat = db.materialDao().getMaterial(item.entityId, uid)
                        if (mat == null) {
                            firestoreSync.deleteMaterial(item.entityId).isSuccess
                        } else {
                            val ok = firestoreSync.pushMaterial(mat).isSuccess
                            if (ok) db.materialDao().update(mat.copy(syncStatus = SyncStatus.SYNCED.name))
                            ok
                        }
                    }
                    "QUIZ" -> {
                        val quiz = db.quizDao().getQuiz(item.entityId, uid)
                        if (quiz == null) true else {
                            val qs = db.quizDao().getQuestionsOnce(quiz.id, uid)
                            val ok = firestoreSync.pushQuizWithQuestions(quiz, qs).isSuccess
                            if (ok) db.quizDao().upsertQuiz(quiz.copy(syncStatus = SyncStatus.SYNCED.name))
                            ok
                        }
                    }
                    "ATTEMPT" -> {
                        val attempt = db.attemptDao().getAttempt(item.entityId, uid)
                        if (attempt == null) true else {
                            val ok = firestoreSync.pushAttempt(attempt).isSuccess
                            if (ok) db.attemptDao().upsertAttempt(attempt.copy(syncStatus = SyncStatus.SYNCED.name))
                            ok
                        }
                    }
                    else -> true
                }
                if (synced) {
                    db.syncQueueDao().deleteById(item.id)
                }
            }

            // Hydrate remote material metadata when local cache is missing entries
            val remoteMaterials = firestoreSync.fetchRemoteMaterials(uid).getOrDefault(emptyList())
            val localIds = db.materialDao().getMaterialsOnce(uid).map { it.id }.toSet()
            remoteMaterials.filter { it.id !in localIds }.forEach { remote ->
                db.materialDao().upsert(remote)
            }

            firestoreSync.pushSettings(prefs.preferences.first())
            prefs.setLastSync(System.currentTimeMillis())
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object SyncScheduler {
    private const val UNIQUE_WORK_NAME = "examforge_cloud_sync"

    fun enqueueWhenConnected(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
