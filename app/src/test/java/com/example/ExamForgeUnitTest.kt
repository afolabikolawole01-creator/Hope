package com.example

import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity
import com.example.data.model.FileFormat
import com.example.data.repository.AnalyticsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamForgeUnitTest {

    @Test
    fun `file format validates extensions and mime types`() {
        assertEquals(FileFormat.PDF, FileFormat.fromExtensionOrMime("pdf", null))
        assertEquals(FileFormat.DOC, FileFormat.fromExtensionOrMime("DOC", null))
        assertEquals(
            FileFormat.DOCX,
            FileFormat.fromExtensionOrMime(
                null,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
        )
        assertEquals(FileFormat.TXT, FileFormat.fromExtensionOrMime("md", "text/markdown"))
        assertEquals(FileFormat.JPG, FileFormat.fromExtensionOrMime("jpeg", "image/jpeg"))
        assertEquals(FileFormat.PNG, FileFormat.fromExtensionOrMime(null, "image/png"))
        assertNull(FileFormat.fromExtensionOrMime("exe", "application/octet-stream"))
        assertNull(FileFormat.fromExtensionOrMime(null, null))
    }

    @Test
    fun `analytics returns empty snapshot when no completed attempts exist`() {
        val incomplete = AttemptEntity(
            id = "a1",
            quizId = "q1",
            userId = "u1",
            quizTitle = "Intro Quiz",
            subject = "Biology",
            totalQuestions = 5,
            isCompleted = false
        )
        val snapshot = AnalyticsCalculator.compute(listOf(incomplete), emptyList())
        assertEquals(0, snapshot.completedAttempts)
        assertEquals(0f, snapshot.averageScorePercent, 0.001f)
        assertNull(snapshot.strongestSubject)
        assertTrue(snapshot.recommendations.isEmpty())
    }

    @Test
    fun `analytics computes averages improvement strongest weakest and missed topics`() {
        val attempts = listOf(
            AttemptEntity(
                id = "a1",
                quizId = "q1",
                userId = "u1",
                quizTitle = "Organic Chemistry 1",
                subject = "Chemistry",
                totalQuestions = 10,
                percentage = 50f,
                isCompleted = true,
                startedAt = 1000L,
                completedAt = 2000L
            ),
            AttemptEntity(
                id = "a2",
                quizId = "q2",
                userId = "u1",
                quizTitle = "Cell Biology 1",
                subject = "Biology",
                totalQuestions = 10,
                percentage = 90f,
                isCompleted = true,
                startedAt = 3000L,
                completedAt = 4000L
            ),
            AttemptEntity(
                id = "a3",
                quizId = "q3",
                userId = "u1",
                quizTitle = "Organic Chemistry 2",
                subject = "Chemistry",
                totalQuestions = 10,
                percentage = 70f,
                isCompleted = true,
                startedAt = 5000L,
                completedAt = 6000L
            ),
            AttemptEntity(
                id = "a4",
                quizId = "q4",
                userId = "u1",
                quizTitle = "Cell Biology 2",
                subject = "Biology",
                totalQuestions = 10,
                percentage = 94f,
                isCompleted = true,
                startedAt = 7000L,
                completedAt = 8000L
            )
        )

        val answers = listOf(
            AnswerEntity("a1", "q1_1", "u1", "Chemistry", "Reaction Rates", "Ch 3", "Wrong", isCorrect = false),
            AnswerEntity("a1", "q1_2", "u1", "Chemistry", "Reaction Rates", "Ch 3", "Wrong", isCorrect = false),
            AnswerEntity("a2", "q2_1", "u1", "Biology", "Mitosis", "Ch 1", "Right", isCorrect = true),
            AnswerEntity("a3", "q3_1", "u1", "Chemistry", "Reaction Rates", "Ch 3", "Right", isCorrect = true)
        )

        val snapshot = AnalyticsCalculator.compute(attempts, answers)
        assertEquals(4, snapshot.completedAttempts)
        assertEquals(76f, snapshot.averageScorePercent, 0.01f)
        assertEquals(94f, snapshot.bestScorePercent, 0.01f)
        assertEquals(4, snapshot.totalQuestionsAnswered)
        // earlyAvg = (50 + 90)/2 = 70; recentAvg = (70 + 94)/2 = 82; delta = +12
        assertEquals(12f, snapshot.improvementDelta, 0.01f)
        assertEquals("Biology", snapshot.strongestSubject?.subject)
        assertEquals("Chemistry", snapshot.weakestSubject?.subject)
        assertNotNull(snapshot.frequentlyMissedTopics.firstOrNull())
        assertEquals("Reaction Rates", snapshot.frequentlyMissedTopics.first().topic)
        assertEquals(2, snapshot.frequentlyMissedTopics.first().missedCount)
        assertEquals(4, snapshot.scoreTrend.size)
        assertTrue(snapshot.recommendations.any { it.contains("Biology") && it.contains("Chemistry") })
        assertTrue(snapshot.recommendations.any { it.contains("Reaction Rates") })
    }
}
