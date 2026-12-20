package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AttemptEntity
import com.example.data.repository.AnalyticsSnapshot
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ScoreTrendLineChart
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubjectBarChart
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PerformanceScreen(
    analytics: AnalyticsSnapshot,
    attempts: List<AttemptEntity>,
    onPracticeTopic: (String) -> Unit,
    onOpenAttemptResult: (AttemptEntity) -> Unit,
    onStartAssessment: () -> Unit
) {
    val completed = attempts.filter { it.isCompleted }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Performance", style = MaterialTheme.typography.headlineLarge)
        }

        if (completed.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No analytics yet",
                    subtitle = "Complete your first assessment to unlock score trends, subject mastery, and personalised coaching tips.",
                    ctaLabel = "Start Assessment",
                    onCtaClick = onStartAssessment,
                    icon = Icons.Rounded.Insights
                )
            }
            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricCard(
                    label = "Average",
                    value = "${analytics.averageScorePercent.toInt()}%",
                    icon = Icons.Rounded.Insights,
                    tint = BrandPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    label = "Best Score",
                    value = "${analytics.bestScorePercent.toInt()}%",
                    icon = Icons.Rounded.EmojiEvents,
                    tint = StatusSuccess,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    label = "Trend",
                    value = "${if (analytics.improvementDelta >= 0) "+" else ""}${analytics.improvementDelta.toInt()}%",
                    icon = if (analytics.improvementDelta >= 0) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                    tint = if (analytics.improvementDelta >= 0) StatusSuccess else StatusWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (analytics.recommendations.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                            Text("Coach Recommendations", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        analytics.recommendations.forEach { rec ->
                            Text(
                                text = "• $rec",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (analytics.scoreTrend.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Score Progression", style = MaterialTheme.typography.titleMedium)
                        ScoreTrendLineChart(points = analytics.scoreTrend)
                    }
                }
            }
        }

        if (analytics.subjectStats.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Subject Mastery", style = MaterialTheme.typography.titleMedium)
                        SubjectBarChart(
                            items = analytics.subjectStats.map { it.subject to it.averagePercentage }
                        )
                    }
                }
            }
        }

        if (analytics.frequentlyMissedTopics.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(18.dp))
                            Text("Frequently Missed Topics", style = MaterialTheme.typography.titleMedium)
                        }
                        analytics.frequentlyMissedTopics.forEach { weak ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(weak.topic, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${weak.subject} · Missed ${weak.missedCount}/${weak.totalCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onPracticeTopic(weak.topic) }) {
                                    Text("Practice")
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Text("Assessment History", style = MaterialTheme.typography.titleLarge) }
        items(completed, key = { it.id }) { attempt ->
            val fmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            val color = when {
                attempt.percentage >= 80f -> StatusSuccess
                attempt.percentage >= 55f -> StatusWarning
                else -> MaterialTheme.colorScheme.error
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAttemptResult(attempt) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attempt.quizTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${attempt.subject} · ${fmt.format(Date(attempt.completedAt ?: attempt.startedAt))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
                        Text(
                            "${attempt.percentage.toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
