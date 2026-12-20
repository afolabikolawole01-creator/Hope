package com.example.data.model

enum class FileFormat(val label: String, val extensions: List<String>, val mimeTypes: List<String>) {
    PDF("PDF", listOf("pdf"), listOf("application/pdf")),
    DOC("DOC", listOf("doc"), listOf("application/msword")),
    DOCX(
        "DOCX",
        listOf("docx"),
        listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ),
    TXT("TXT", listOf("txt", "md", "csv"), listOf("text/plain", "text/markdown", "text/csv")),
    JPG("JPG", listOf("jpg", "jpeg"), listOf("image/jpeg")),
    PNG("PNG", listOf("png"), listOf("image/png"));

    val isImage: Boolean get() = this == JPG || this == PNG

    companion object {
        fun fromExtensionOrMime(extension: String?, mimeType: String?): FileFormat? {
            val cleanExt = extension?.lowercase()?.trimStart('.')
            if (!cleanExt.isNullOrBlank()) {
                entries.firstOrNull { cleanExt in it.extensions }?.let { return it }
            }
            val cleanMime = mimeType?.lowercase()
            if (!cleanMime.isNullOrBlank()) {
                entries.firstOrNull { cleanMime in it.mimeTypes }?.let { return it }
                if (cleanMime.startsWith("image/jpeg")) return JPG
                if (cleanMime.startsWith("image/png")) return PNG
                if (cleanMime.startsWith("text/")) return TXT
            }
            return null
        }
    }
}

enum class ProcessingStage(val label: String, val stepIndex: Int) {
    UPLOADING("Uploading", 0),
    READING("Reading document", 1),
    EXTRACTING("Extracting text", 2),
    ANALYSING("Analysing content", 3),
    IDENTIFYING_TOPICS("Identifying topics", 4),
    PREPARING_ASSESSMENT("Preparing assessment", 5),
    COMPLETED("Completed", 6),
    FAILED("Failed", -1);

    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED
}

enum class QuestionType(val label: String, val shortLabel: String) {
    MULTIPLE_CHOICE("Multiple Choice", "MCQ"),
    TRUE_FALSE("True / False", "T/F"),
    FILL_BLANK("Fill in the Blanks", "Fill"),
    SHORT_ANSWER("Short Answer", "Short"),
    STRUCTURED("Structured Question", "Struct"),
    CALCULATION("Calculation", "Calc"),
    MIXED("Mixed Assessment", "Mixed");

    companion object {
        val concreteTypes: List<QuestionType> = entries.filter { it != MIXED }
    }
}

enum class Difficulty(val label: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard"),
    MIXED("Mixed")
}

enum class AssessmentScope(val label: String) {
    ENTIRE_DOCUMENT("Entire Document"),
    SPECIFIC_CHAPTER("Specific Chapter"),
    SPECIFIC_TOPIC("Specific Topic"),
    SELECTED_MATERIALS("Selected Materials"),
    MISSED_TOPICS("Previously Missed Topics")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SyncStatus(val label: String) {
    LOCAL_ONLY("Local Only"),
    PENDING_SYNC("Queued for Sync"),
    SYNCED("Synced"),
    ERROR("Sync Error")
}

enum class AccountRole(val label: String) {
    STUDENT("Student"),
    TEACHER("Teacher"),
    ADMIN("Admin")
}
