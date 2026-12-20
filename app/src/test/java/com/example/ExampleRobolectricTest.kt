package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.GeminiAiRepository
import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity
import com.example.data.local.ExamForgeDatabase
import com.example.data.local.FolderEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuizEntity
import com.example.data.model.QuestionType
import com.example.data.repository.AssessmentRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: ExamForgeDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ExamForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches ExamForge`() {
        assertEquals("ExamForge", context.getString(R.string.app_name))
    }

    @Test
    fun `room enforces strict user isolation and cascade delete`() = runBlocking {
        db.folderDao().upsert(FolderEntity(id = "f_a", userId = "student_a", name = "Physics"))
        db.folderDao().upsert(FolderEntity(id = "f_b", userId = "student_b", name = "History"))

        db.materialDao().upsert(
            MaterialEntity(
                id = "m_a",
                userId = "student_a",
                title = "Kinematics Notes",
                subject = "Physics",
                fileFormat = "PDF",
                localFilePath = "/tmp/a.pdf",
                fileSizeBytes = 1024L,
                processingStage = "COMPLETED"
            )
        )
        db.materialDao().upsert(
            MaterialEntity(
                id = "m_b",
                userId = "student_b",
                title = "World War II Essay",
                subject = "History",
                fileFormat = "DOCX",
                localFilePath = "/tmp/b.docx",
                fileSizeBytes = 2048L,
                processingStage = "COMPLETED"
            )
        )

        val studentAMaterials = db.materialDao().observeMaterials("student_a").first()
        val studentBMaterials = db.materialDao().observeMaterials("student_b").first()
        assertEquals(listOf("m_a"), studentAMaterials.map { it.id })
        assertEquals(listOf("m_b"), studentBMaterials.map { it.id })
        assertNull(db.materialDao().getMaterial("m_b", "student_a"))

        // Verify cascade delete: Quiz -> Questions & Attempts -> Answers
        db.quizDao().upsertQuiz(
            QuizEntity(
                id = "q_a",
                userId = "student_a",
                title = "Motion Quiz",
                subject = "Physics",
                questionCount = 1,
                difficulty = "MEDIUM",
                questionType = "MULTIPLE_CHOICE",
                scope = "ENTIRE_DOCUMENT"
            )
        )
        db.quizDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "qq_1",
                    quizId = "q_a",
                    userId = "student_a",
                    orderIndex = 0,
                    type = "MULTIPLE_CHOICE",
                    difficulty = "MEDIUM",
                    prompt = "Unit of force?",
                    optionsJson = "[\"Newton\",\"Joule\"]",
                    correctAnswer = "Newton",
                    explanation = "Force is measured in Newtons."
                )
            )
        )
        db.attemptDao().upsertAttempt(
            AttemptEntity(
                id = "att_1",
                quizId = "q_a",
                userId = "student_a",
                quizTitle = "Motion Quiz",
                subject = "Physics",
                totalQuestions = 1
            )
        )
        db.attemptDao().upsertAnswer(
            AnswerEntity(
                attemptId = "att_1",
                questionId = "qq_1",
                userId = "student_a",
                subject = "Physics",
                topicRef = "Forces",
                chapterRef = "Ch 1",
                selectedAnswer = "Newton"
            )
        )

        db.quizDao().deleteQuiz("q_a", "student_a")
        assertTrue(db.quizDao().getQuestionsOnce("q_a", "student_a").isEmpty())
        assertNull(db.attemptDao().getAttempt("att_1", "student_a"))
        assertTrue(db.attemptDao().getAnswersOnce("att_1", "student_a").isEmpty())
    }

    @Test
    fun `assessment repository evaluates all question types accurately`() {
        val repo = AssessmentRepository(
            quizDao = db.quizDao(),
            attemptDao = db.attemptDao(),
            materialDao = db.materialDao(),
            syncQueueDao = db.syncQueueDao(),
            aiRepository = GeminiAiRepository()
        )

        val mcq = QuestionEntity(
            id = "1", quizId = "q", userId = "u", orderIndex = 0,
            type = QuestionType.MULTIPLE_CHOICE.name, difficulty = "EASY",
            prompt = "SI unit of force?", optionsJson = "[\"Newton\",\"Watt\"]",
            correctAnswer = "Newton", explanation = "SI unit is Newton."
        )
        assertTrue(repo.evaluateAnswer(mcq, "  newton "))
        assertFalse(repo.evaluateAnswer(mcq, "Watt"))
        assertFalse(repo.evaluateAnswer(mcq, ""))

        val tf = mcq.copy(type = QuestionType.TRUE_FALSE.name, correctAnswer = "False")
        assertTrue(repo.evaluateAnswer(tf, "false"))
        assertFalse(repo.evaluateAnswer(tf, "True"))

        val fill = mcq.copy(
            type = QuestionType.FILL_BLANK.name,
            correctAnswer = "mitochondria",
            acceptedKeywordsCsv = "mitochondrion|mitochondria"
        )
        assertTrue(repo.evaluateAnswer(fill, "The mitochondrion"))
        assertFalse(repo.evaluateAnswer(fill, "ribosome"))

        val calc = mcq.copy(type = QuestionType.CALCULATION.name, correctAnswer = "9.81 m/s^2")
        assertTrue(repo.evaluateAnswer(calc, "9.81"))
        assertTrue(repo.evaluateAnswer(calc, "9.814 m/s2"))
        assertFalse(repo.evaluateAnswer(calc, "10.2"))

        val shortAns = mcq.copy(
            type = QuestionType.SHORT_ANSWER.name,
            correctAnswer = "Acceleration is proportional to net force",
            acceptedKeywordsCsv = "acceleration|net force"
        )
        assertTrue(repo.evaluateAnswer(shortAns, "It measures acceleration under load"))
        assertFalse(repo.evaluateAnswer(shortAns, "Energy is conserved"))
    }

    @Test
    fun `gemini parser validates schema deduplicates prompts and repairs options`() {
        val ai = GeminiAiRepository()
        val raw = """
            {
              "questions": [
                {
                  "type": "MULTIPLE_CHOICE",
                  "difficulty": "MEDIUM",
                  "prompt": "What powers cellular respiration?",
                  "options": ["Ribosomes", "Nucleus", "Golgi body"],
                  "correctAnswer": "Mitochondria",
                  "explanation": "ATP synthesis happens in mitochondria.",
                  "chapterRef": "Chapter 2",
                  "topicRef": "Cell Energy",
                  "marks": 2
                },
                {
                  "type": "MULTIPLE_CHOICE",
                  "difficulty": "MEDIUM",
                  "prompt": "what powers cellular respiration?",
                  "options": ["A", "B"],
                  "correctAnswer": "A",
                  "explanation": "Duplicate prompt should be dropped."
                },
                {
                  "type": "TRUE_FALSE",
                  "difficulty": "EASY",
                  "prompt": "DNA is double stranded.",
                  "options": ["Maybe"],
                  "correctAnswer": "true",
                  "explanation": "DNA forms a double helix."
                },
                {
                  "type": "SHORT_ANSWER",
                  "difficulty": "HARD",
                  "prompt": "Invalid blank answer question",
                  "correctAnswer": "   "
                }
              ]
            }
        """.trimIndent()

        val parsed = ai.parseAndValidateQuestions(raw)
        assertEquals(2, parsed.size)

        val q1 = parsed[0]
        assertEquals(4, q1.options.size)
        assertTrue(q1.options.contains("Mitochondria"))
        assertEquals(2, q1.marks)

        val q2 = parsed[1]
        assertEquals(listOf("True", "False"), q2.options)
        assertEquals("True", q2.correctAnswer)
    }
}
