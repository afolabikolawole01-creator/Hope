package com.example.data.storage

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.FileFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportedFileResult(
    val displayName: String,
    val format: FileFormat,
    val localPath: String,
    val sizeBytes: Long
)

class FileStorageManager(private val context: Context) {
    companion object {
        const val MAX_FILE_SIZE_BYTES = 25L * 1024L * 1024L // 25 MB safety limit
        const val MIN_FILE_SIZE_BYTES = 1L
    }

    private fun userMaterialsDir(userId: String): File {
        val dir = File(context.filesDir, "materials/$userId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun userProfilesDir(userId: String): File {
        val dir = File(context.filesDir, "profiles/$userId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createCameraCaptureFile(): File {
        val dir = File(context.cacheDir, "captures")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "note_${System.currentTimeMillis()}.jpg")
    }

    suspend fun importUri(userId: String, uri: Uri, overrideFormat: FileFormat? = null): Result<ImportedFileResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri)
                var displayName = "Study_Material"
                var reportedSize = -1L

                if (uri.scheme == "content") {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (nameIdx >= 0) {
                                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                                }
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    reportedSize = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                } else {
                    uri.lastPathSegment?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }

                if (reportedSize > MAX_FILE_SIZE_BYTES) {
                    throw IllegalArgumentException("File exceeds the 25 MB limit. Please upload a smaller file or split the chapters.")
                }

                val extension = displayName.substringAfterLast('.', missingDelimiterValue = "")
                val format = overrideFormat ?: FileFormat.fromExtensionOrMime(extension, mimeType)
                    ?: throw IllegalArgumentException("Unsupported file format. Supported: PDF, DOC, DOCX, TXT, JPG, PNG.")

                val safeExt = format.extensions.first()
                val targetFile = File(userMaterialsDir(userId), "${UUID.randomUUID()}.$safeExt")
                var bytesCopied = 0L

                val inputStream = resolver.openInputStream(uri)
                    ?: throw IllegalStateException("Could not open the selected file. It may have been moved or deleted.")

                inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            bytesCopied += read
                            if (bytesCopied > MAX_FILE_SIZE_BYTES) {
                                output.close()
                                targetFile.delete()
                                throw IllegalArgumentException("File exceeds the 25 MB upload limit.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                if (bytesCopied < MIN_FILE_SIZE_BYTES) {
                    targetFile.delete()
                    throw IllegalArgumentException("The selected file is empty and cannot be analysed.")
                }

                val cleanTitle = displayName.substringBeforeLast('.', missingDelimiterValue = displayName)
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .ifBlank { "Study Note" }

                ImportedFileResult(
                    displayName = cleanTitle,
                    format = format,
                    localPath = targetFile.absolutePath,
                    sizeBytes = bytesCopied
                )
            }
        }

    suspend fun saveProfilePhoto(userId: String, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetFile = File(userProfilesDir(userId), "avatar_${System.currentTimeMillis()}.jpg")
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to read the selected image.")
                var copied = 0L
                input.use { stream ->
                    FileOutputStream(targetFile).use { out ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (copied > 10L * 1024L * 1024L) {
                                out.close()
                                targetFile.delete()
                                throw IllegalArgumentException("Profile image must be under 10 MB.")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                }
                if (copied <= 0L) {
                    targetFile.delete()
                    throw IllegalArgumentException("Selected image is empty.")
                }
                targetFile.absolutePath
            }
        }

    suspend fun extractReadableText(localPath: String, format: FileFormat): String =
        withContext(Dispatchers.IO) {
            val file = File(localPath)
            if (!file.exists() || file.length() == 0L) {
                throw IllegalStateException("Stored file is missing or empty.")
            }

            when (format) {
                FileFormat.TXT -> {
                    val content = file.readText(Charsets.UTF_8).trim()
                    if (content.isBlank()) throw IllegalArgumentException("The text document contains no readable content.")
                    content.take(40_000)
                }

                FileFormat.DOCX -> {
                    val extracted = extractTextFromDocx(file)
                    if (extracted.isNotBlank()) extracted.take(40_000)
                    else "DOCX document uploaded (${formatBytes(file.length())}). Full rich-text extraction requires server-side Gemini AI via Firebase."
                }

                FileFormat.PDF -> {
                    val raw = extractPrintablePdfStrings(file)
                    if (raw.length >= 60) raw.take(40_000)
                    else "PDF document uploaded (${formatBytes(file.length())}). Full OCR and deep PDF layout parsing require Firebase AI Logic (Gemini)."
                }

                FileFormat.DOC -> {
                    val raw = extractPrintableAscii(file, maxChars = 6000)
                    if (raw.length >= 60) raw
                    else "Legacy DOC file uploaded (${formatBytes(file.length())}). Full document extraction requires Firebase AI Logic (Gemini)."
                }

                FileFormat.JPG, FileFormat.PNG -> {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                    if (options.outWidth <= 0 || options.outHeight <= 0) {
                        throw IllegalArgumentException("The image file appears corrupted or unreadable.")
                    }
                    "Scanned note image (${options.outWidth}×${options.outHeight} px, ${formatBytes(file.length())}). Live OCR handwriting transcription requires Firebase AI Logic (Gemini)."
                }
            }
        }

    private fun extractTextFromDocx(file: File): String {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(file.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val xml = zip.bufferedReader(Charsets.UTF_8).readText()
                        val cleaned = xml
                            .replace(Regex("</w:p>"), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace(Regex("&amp;"), "&")
                            .replace(Regex("&lt;"), "<")
                            .replace(Regex("&gt;"), ">")
                            .replace(Regex("[ \\t]+"), " ")
                            .replace(Regex("\\n\\s+"), "\n")
                            .trim()
                        sb.append(cleaned)
                        break
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return sb.toString().trim()
    }

    private fun extractPrintablePdfStrings(file: File): String {
        val bytes = file.readBytes()
        val sample = bytes.take(256 * 1024).toByteArray().toString(Charsets.ISO_8859_1)
        val regex = Regex("\\(([^()\\\\]{4,180})\\)")
        val matches = regex.findAll(sample)
            .map { it.groupValues[1].trim() }
            .filter { token -> token.count { it.isLetterOrDigit() } >= 4 && token.none { it.code < 32 } }
            .take(150)
            .toList()
        return matches.joinToString(" ").trim()
    }

    private fun extractPrintableAscii(file: File, maxChars: Int): String {
        val bytes = file.readBytes().take(128 * 1024)
        val sb = StringBuilder()
        var current = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 32..126 || c == 10 || c == 13) {
                current.append(c.toChar())
            } else {
                if (current.length >= 6) {
                    sb.append(current.toString().trim()).append(' ')
                    if (sb.length >= maxChars) break
                }
                current = StringBuilder()
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim().take(maxChars)
    }

    fun deleteFile(localPath: String?) {
        if (localPath.isNullOrBlank()) return
        runCatching {
            val f = File(localPath)
            if (f.exists()) f.delete()
        }
    }

    fun deleteAllUserFiles(userId: String) {
        runCatching { File(context.filesDir, "materials/$userId").deleteRecursively() }
        runCatching { File(context.filesDir, "profiles/$userId").deleteRecursively() }
    }

    fun computeUserStorageBytes(userId: String): Long {
        val materialsSize = folderSize(File(context.filesDir, "materials/$userId"))
        val profileSize = folderSize(File(context.filesDir, "profiles/$userId"))
        return materialsSize + profileSize
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }
}
