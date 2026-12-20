package com.example.data.repository

import android.net.Uri
import com.example.data.ai.AiRepository
import com.example.data.local.FolderDao
import com.example.data.local.FolderEntity
import com.example.data.local.MaterialDao
import com.example.data.local.MaterialEntity
import com.example.data.local.SyncQueueDao
import com.example.data.local.SyncQueueEntity
import com.example.data.model.FileFormat
import com.example.data.model.ProcessingStage
import com.example.data.model.SyncStatus
import com.example.data.storage.FileStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

class MaterialRepository(
    private val materialDao: MaterialDao,
    private val folderDao: FolderDao,
    private val syncQueueDao: SyncQueueDao,
    private val fileStorageManager: FileStorageManager,
    private val aiRepository: AiRepository
) {
    fun observeMaterials(userId: String): Flow<List<MaterialEntity>> = materialDao.observeMaterials(userId)

    fun observeFolders(userId: String): Flow<List<FolderEntity>> = folderDao.observeFolders(userId)

    suspend fun createFolder(userId: String, name: String, colorHex: String = "#3157D5"): Result<FolderEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = name.trim()
                if (clean.isBlank()) throw IllegalArgumentException("Folder name cannot be empty.")
                val folder = FolderEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    name = clean,
                    colorHex = colorHex
                )
                folderDao.upsert(folder)
                folder
            }
        }

    suspend fun deleteFolder(userId: String, folderId: String) = withContext(Dispatchers.IO) {
        folderDao.delete(folderId, userId)
    }

    suspend fun uploadAndAnalyzeMaterial(
        userId: String,
        uri: Uri,
        titleOverride: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?,
        overrideFormat: FileFormat? = null
    ): Result<MaterialEntity> = withContext(Dispatchers.IO) {
        val cleanSubject = subject.trim().ifBlank { "General Studies" }
        val imported = fileStorageManager.importUri(userId, uri, overrideFormat).getOrElse {
            return@withContext Result.failure(it)
        }

        val finalTitle = titleOverride.trim().ifBlank { imported.displayName }
        val materialId = UUID.randomUUID().toString()
        var current = MaterialEntity(
            id = materialId,
            userId = userId,
            title = finalTitle,
            subject = cleanSubject,
            folderId = folderId,
            chapter = chapter.trim(),
            topic = topic.trim(),
            description = description.trim(),
            fileFormat = imported.format.name,
            localFilePath = imported.localPath,
            fileSizeBytes = imported.sizeBytes,
            processingStage = ProcessingStage.UPLOADING.name,
            processingProgress = 0.14f,
            syncStatus = SyncStatus.PENDING_SYNC.name
        )

        materialDao.upsert(current)
        syncQueueDao.enqueue(
            SyncQueueEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                entityType = "MATERIAL",
                entityId = materialId,
                action = "UPLOAD"
            )
        )

        runAnalysisPipeline(current, imported.format)
    }

    suspend fun retryAnalysis(userId: String, materialId: String): Result<MaterialEntity> =
        withContext(Dispatchers.IO) {
            val mat = materialDao.getMaterial(materialId, userId)
                ?: return@withContext Result.failure(IllegalStateException("Material not found."))
            val format = FileFormat.entries.firstOrNull { it.name == mat.fileFormat }
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported format: ${mat.fileFormat}"))
            runAnalysisPipeline(mat, format)
        }

    private suspend fun runAnalysisPipeline(
        initial: MaterialEntity,
        format: FileFormat
    ): Result<MaterialEntity> {
        var current = initial
        return try {
            current = current.copy(
                processingStage = ProcessingStage.READING.name,
                processingProgress = 0.28f,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            materialDao.update(current)
            delay(180)

            current = current.copy(
                processingStage = ProcessingStage.EXTRACTING.name,
                processingProgress = 0.42f,
                updatedAt = System.currentTimeMillis()
            )
            materialDao.update(current)

            val extractedText = fileStorageManager.extractReadableText(current.localFilePath, format)

            val analysis = aiRepository.analyzeMaterial(current, extractedText) { stage, progress ->
                current = current.copy(
                    processingStage = stage.name,
                    processingProgress = progress,
                    extractedText = extractedText,
                    updatedAt = System.currentTimeMillis()
                )
                materialDao.update(current)
            }.getOrThrow()

            current = current.copy(
                extractedText = extractedText,
                summary = analysis.summary,
                chaptersJson = JSONArray(analysis.chapters).toString(),
                topicsJson = JSONArray(analysis.topics).toString(),
                keyDefinitionsJson = JSONArray(analysis.definitions).toString(),
                keyFormulasJson = JSONArray(analysis.formulas).toString(),
                isSampleAnalysis = analysis.isSampleAi,
                processingStage = ProcessingStage.COMPLETED.name,
                processingProgress = 1.0f,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            materialDao.update(current)
            Result.success(current)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failed = current.copy(
                processingStage = ProcessingStage.FAILED.name,
                processingProgress = 0f,
                errorMessage = e.localizedMessage ?: "Failed to analyse document.",
                updatedAt = System.currentTimeMillis()
            )
            materialDao.update(failed)
            Result.failure(e)
        }
    }

    suspend fun renameAndOrganize(
        userId: String,
        materialId: String,
        title: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mat = materialDao.getMaterial(materialId, userId)
                ?: throw IllegalStateException("Material not found.")
            val cleanTitle = title.trim()
            if (cleanTitle.isBlank()) throw IllegalArgumentException("Title cannot be empty.")
            materialDao.update(
                mat.copy(
                    title = cleanTitle,
                    subject = subject.trim().ifBlank { "General Studies" },
                    chapter = chapter.trim(),
                    topic = topic.trim(),
                    description = description.trim(),
                    folderId = folderId,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteMaterial(userId: String, materialId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val mat = materialDao.getMaterial(materialId, userId)
                    ?: throw IllegalStateException("Material not found.")
                fileStorageManager.deleteFile(mat.localFilePath)
                materialDao.delete(materialId, userId)
                syncQueueDao.enqueue(
                    SyncQueueEntity(
                        id = UUID.randomUUID().toString(),
                        userId = userId,
                        entityType = "MATERIAL",
                        entityId = materialId,
                        action = "DELETE"
                    )
                )
            }
        }
}
