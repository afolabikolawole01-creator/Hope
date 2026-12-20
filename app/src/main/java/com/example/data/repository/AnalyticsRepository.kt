package com.example.data.repository

import com.example.data.local.AnswerEntity
import com.example.data.local.AttemptEntity

data class SubjectStat(
    val subject: String,
    val averagePercentage: Float,
    val attemptsCount: Int
)

data class TopicWeakness(
    val topic: String,
    val subject: String,
    val missedCount: Int,
    val totalCount: Int
) {
    val accuracyPercent: Float
        get() = if (totalCount > 0) ((totalCount - missedCount).toFloat() / totalCount.toFloat()) * 100f else 0f
}

data class AnalyticsSnapshot(
    val completedAttempts: Int = 0,
    val averageScorePercent: Float = 0f,
    val bestScorePercent: Float = 0f,
    val totalQuestionsAnswered: Int = 0,
    val improvementDelta: Float = 0f,
    val subjectStats: List<SubjectStat> = emptyList(),
    val strongestSubject: SubjectStat? = null,
    val weakestSubject: SubjectStat? = null,
    val frequentlyMissedTopics: List<TopicWeakness> = emptyList(),
    val scoreTrend: List<Pair<String, Float>> = emptyList(),
    val recommendations: List<String> = emptyList()
)

object AnalyticsCalculator {
    fun compute(attempts: List<AttemptEntity>, answers: List<AnswerEntity>): AnalyticsSnapshot {
        val completed = attempts
            .filter { it.isCompleted }
            .sortedBy { it.completedAt ?: it.startedAt }

        if (completed.isEmpty()) {
            return AnalyticsSnapshot()
        }

        val avg = completed.map { it.percentage }.average().toFloat()
        val best = completed.maxOf { it.percentage }
        val totalAnswered = answers.count { it.selectedAnswer.isNotBlank() }

        val improvement = if (completed.size >= 2) {
            val mid = (completed.size / 2).coerceAtLeast(1)
            val earlyAvg = completed.take(mid).map { it.percentage }.average().toFloat()
            val recentAvg = completed.drop(mid).map { it.percentage }.average().toFloat()
            recentAvg - earlyAvg
        } else {
            0f
        }

        val subjectStats = completed
            .groupBy { it.subject.ifBlank { "General" } }
            .map { (subject, list) ->
                SubjectStat(
                    subject = subject,
                    averagePercentage = list.map { it.percentage }.average().toFloat(),
                    attemptsCount = list.size
                )
            }
            .sortedByDescending { it.averagePercentage }

        val strongest = subjectStats.firstOrNull()
        val weakest = subjectStats.lastOrNull()?.takeIf { subjectStats.size >= 2 || it.averagePercentage < 75f }

        val completedIds = completed.map { it.id }.toSet()
        val missedTopics = answers
            .filter { it.attemptId in completedIds && it.topicRef.isNotBlank() }
            .groupBy { it.topicRef to it.subject }
            .map { (key, list) ->
                val missed = list.count { it.isCorrect != true }
                TopicWeakness(
                    topic = key.first,
                    subject = key.second,
                    missedCount = missed,
                    totalCount = list.size
                )
            }
            .filter { it.missedCount > 0 }
            .sortedWith(compareByDescending<TopicWeakness> { it.missedCount }.thenBy { it.accuracyPercent })
            .take(6)

        val trend = completed.takeLast(8).mapIndexed { index, attempt ->
            val shortLabel = "#${index + 1}"
            shortLabel to attempt.percentage
        }

        val recommendations = buildList {
            if (strongest != null && weakest != null && strongest.subject != weakest.subject) {
                add(
                    "You perform well in ${strongest.subject} (${strongest.averagePercentage.toInt()}%) but need more practice with ${weakest.subject} (${weakest.averagePercentage.toInt()}%)."
                )
            }
            missedTopics.firstOrNull()?.let { top ->
                add(
                    "Prioritise \"${top.topic}\" — you missed ${top.missedCount} of ${top.totalCount} questions there (${top.accuracyPercent.toInt()}% accuracy)."
                )
            }
            if (improvement > 3f) {
                add("Strong upward momentum! Your recent assessments improved by +${improvement.toInt()}% compared with earlier attempts.")
            } else if (improvement < -3f) {
                add("Your recent scores dipped by ${improvement.toInt()}%. Try a short untimed review of previously missed topics.")
            } else if (avg >= 80f) {
                add("Excellent mastery (${avg.toInt()}% average). Try stepping up to Hard difficulty or Timed mode.")
            } else {
                add("Take a 10-question practice drill on your lowest-scoring topics to lock in retention.")
            }
        }

        return AnalyticsSnapshot(
            completedAttempts = completed.size,
            averageScorePercent = avg,
            bestScorePercent = best,
            totalQuestionsAnswered = totalAnswered,
            improvementDelta = improvement,
            subjectStats = subjectStats,
            strongestSubject = strongest,
            weakestSubject = weakest,
            frequentlyMissedTopics = missedTopics,
            scoreTrend = trend,
            recommendations = recommendations
        )
    }
}
