package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.ForecastDay
import com.example.data.repository.StatsSnapshot
import com.example.data.repository.VocabCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSuomiColors
import java.util.Locale

@Composable
fun StatsScreen(
    stats: StatsSnapshot,
    onEditCard: (VocabCard) -> Unit,
    modifier: Modifier = Modifier
) {
    val suomiColors = LocalSuomiColors.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Thống kê học tập",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // 2x2 KPI grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            title = "Chuỗi ngày",
                            value = "${stats.streakDays} ngày",
                            icon = Icons.Filled.LocalFireDepartment,
                            tint = suomiColors.streakAccent,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_streak_card")
                        )
                        KpiStatCard(
                            title = "Lượt ôn hôm nay",
                            value = "${stats.reviewsToday}",
                            subtitle = "Tổng ${stats.totalReviews} lượt",
                            icon = Icons.Outlined.Insights,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_reviews_card")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            title = "Tỷ lệ nhớ",
                            value = "${stats.retentionPercent}%",
                            subtitle = if (stats.totalReviews == 0) "Chưa có dữ liệu" else "Dựa trên lịch sử ôn",
                            icon = Icons.Outlined.CheckCircle,
                            tint = suomiColors.reviewBadgeFg,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_retention_card")
                        )
                        KpiStatCard(
                            title = "Thời gian học",
                            value = "${stats.studyMinutesToday} phút",
                            subtitle = "Tổng ${stats.totalStudyMinutes} phút",
                            icon = Icons.Outlined.AccessTime,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_time_card")
                        )
                    }
                }
            }

            // Card status distribution
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Phân bố ${stats.totalCards} thẻ",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill("Mới: ${stats.newCards}", suomiColors.newBadgeBg, suomiColors.newBadgeFg)
                            StatusPill("Đang học: ${stats.learningCards}", suomiColors.learningBadgeBg, suomiColors.learningBadgeFg)
                            StatusPill("Ôn tập: ${stats.reviewCards}", suomiColors.reviewBadgeBg, suomiColors.reviewBadgeFg)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill("Hay quên: ${stats.leechCards}", suomiColors.leechBadgeBg, suomiColors.leechBadgeFg)
                            StatusPill(
                                "Đang ẩn: ${stats.suspendedCards}",
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 30-day review forecast bar chart
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Lịch ôn 30 ngày tới",
                                style = MaterialTheme.typography.titleMedium
                            )
                            val totalNext30 = stats.forecast30Days.sumOf { it.dueCount }
                            Text(
                                text = "$totalNext30 lượt dự kiến",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Forecast30DaysChart(
                            days = stats.forecast30Days,
                            barColor = MaterialTheme.colorScheme.primary,
                            todayBarColor = MaterialTheme.colorScheme.secondary,
                            gridColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Hôm nay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("+15 ngày", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("+30 ngày", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val peakDay = stats.forecast30Days.maxByOrNull { it.dueCount }
                        if (peakDay != null && peakDay.dueCount > 0) {
                            Text(
                                text = "Ngày cao điểm: ${peakDay.label} (${peakDay.dueCount} thẻ đến hạn)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (stats.modeStats.isNotEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stats_mode_breakdown_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Hiệu quả theo chế độ ôn",
                                style = MaterialTheme.typography.titleMedium
                            )
                            stats.modeStats.forEachIndexed { idx, ms ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = ms.mode.labelVi,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusPill(
                                            text = "${ms.totalReviews} lượt",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        StatusPill(
                                            text = "Nhớ ${ms.retentionPercent}%",
                                            containerColor = suomiColors.reviewBadgeBg,
                                            contentColor = suomiColors.reviewBadgeFg
                                        )
                                    }
                                }
                                if (idx < stats.modeStats.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Top 20 hardest cards
            item {
                Text(
                    text = "20 từ khó nhất",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (stats.hardestCards.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sau khi bạn bắt đầu ôn tập, danh sách 20 từ có độ khó FSRS và số lần quên cao nhất sẽ hiện ở đây.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            stats.hardestCards.forEachIndexed { idx, card ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable { onEditCard(card) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}.",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(28.dp)
                                        )
                                        Column {
                                            Text(
                                                text = card.lemma,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = card.primaryMeaning,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Quên ${card.lapses} lần",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (card.isLeech) suomiColors.leechBadgeFg else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Độ khó ${String.format(Locale.US, "%.1f", card.difficulty)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (idx < stats.hardestCards.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Forecast30DaysChart(
    days: List<ForecastDay>,
    barColor: Color,
    todayBarColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = days.size.coerceAtLeast(1)
        val maxVal = (days.maxOfOrNull { it.dueCount } ?: 1).coerceAtLeast(1)
        val w = size.width
        val h = size.height

        // Subtle baseline & midpoint gridlines
        drawLine(
            color = gridColor,
            start = Offset(0f, h),
            end = Offset(w, h),
            strokeWidth = 2f
        )
        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1f
        )

        val slotW = w / count
        val barW = (slotW * 0.65f).coerceAtLeast(3f)
        val gap = (slotW - barW) / 2f

        days.forEachIndexed { idx, day ->
            val ratio = day.dueCount.toFloat() / maxVal.toFloat()
            val barH = if (day.dueCount > 0) (ratio * (h - 8f)).coerceAtLeast(6f) else 2f
            val left = idx * slotW + gap
            val top = h - barH
            drawRoundRect(
                color = if (idx == 0) todayBarColor else barColor,
                topLeft = Offset(left, top),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}
