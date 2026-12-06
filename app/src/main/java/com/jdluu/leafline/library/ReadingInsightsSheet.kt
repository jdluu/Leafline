package com.jdluu.leafline.library

import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.LibraryViewModel
import com.jdluu.leafline.library.data.ReadingAggregate
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.leaflineEnterTransition
import com.jdluu.leafline.theme.leaflineExitTransition
import com.jdluu.leafline.theme.leaflineTween
import com.jdluu.leafline.theme.rememberReduceMotion
import com.jdluu.leafline.theme.sheetBelowStatusBar
import java.time.LocalDate
import androidx.compose.ui.res.pluralStringResource

@Composable
private fun InsightMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    emphasised: Boolean = true
) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = if (emphasised) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingInsightsSheet(
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit
) {
    val stringRes = LocalResources.current

    var todayStats by remember { mutableStateOf(ReadingAggregate.EMPTY) }
    var pastSevenDaysStats by remember { mutableStateOf(ReadingAggregate.EMPTY) }
    var recentDailyStats by remember { mutableStateOf<List<Pair<LocalDate, ReadingAggregate>>>(emptyList()) }
    var selectedDayIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        todayStats = viewModel.getTodayAggregate()
        pastSevenDaysStats = viewModel.getPastSevenDaysAggregate()
        recentDailyStats = viewModel.getRecentDailyAggregates(7)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                .padding(bottom = Spacing.lg)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = stringResource(R.string.reading_insights_reading_insights),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.reading_insights_100_private_and_on_device_no),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(Spacing.md))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        text = stringResource(R.string.reading_insights_today),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            InsightMetric(
                                value = formatReadingDuration(todayStats.activeDurationMillis, stringRes),
                                label = stringResource(R.string.book_detail_time_read),
                                modifier = Modifier.weight(1f)
                            )
                            InsightMetric(
                                value = "${todayStats.sessionCount}",
                                label = stringResource(R.string.book_detail_sessions),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            InsightMetric(
                                value = "${todayStats.booksOpened}",
                                label = stringResource(R.string.reading_insights_books_opened),
                                modifier = Modifier.weight(1f)
                            )
                            InsightMetric(
                                value = formatReadingDuration(
                                    if (todayStats.sessionCount > 0) {
                                        todayStats.activeDurationMillis / todayStats.sessionCount
                                    } else {
                                        0L
                                    },
                                    stringRes
                                ),
                                label = stringResource(R.string.reading_insights_avg_session),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            Text(
                text = stringResource(R.string.reading_insights_past_7_days),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = pluralStringResource(R.plurals.reading_insights_total_across_sessions, pastSevenDaysStats.sessionCount, formatReadingDuration(pastSevenDaysStats.activeDurationMillis, stringRes), pastSevenDaysStats.sessionCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(Spacing.md))

            val reduceMotion = rememberReduceMotion()

            AnimatedVisibility(
                visible = selectedDayIndex != null,
                enter = leaflineEnterTransition(reduceMotion),
                exit = leaflineExitTransition(reduceMotion)
            ) {
                selectedDayIndex?.let { idx ->
                    if (idx in recentDailyStats.indices) {
                        val (selectedDate, selectedAgg) = recentDailyStats[idx]
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = Spacing.xs)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedDate.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}, ${selectedDate.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${selectedDate.dayOfMonth}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.reading_insights_session_count, selectedAgg.sessionCount, formatReadingDuration(selectedAgg.activeDurationMillis, stringRes), selectedAgg.sessionCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            val maxMinutes = (recentDailyStats.maxOfOrNull { it.second.activeMinutes } ?: 0L).coerceAtLeast(15L)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(Spacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                recentDailyStats.forEachIndexed { index, (date, agg) ->
                    val isSelected = selectedDayIndex == index
                    val isToday = date == LocalDate.now()
                    val targetRatio = (agg.activeMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.06f, 1f)
                    val animatedRatio by animateFloatAsState(
                        targetValue = targetRatio,
                        animationSpec = leaflineTween(400, reduceMotion),
                        label = "chartBarHeight"
                    )
                    val dayLabel = date.dayOfWeek.name.take(3)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                selectedDayIndex = if (selectedDayIndex == index) null else index
                            }
                            .padding(vertical = 4.dp)
                            .semantics {
                                contentDescription = stringRes.getString(R.string.reading_insights_minutes_sessions, dayLabel.toString(), agg.activeMinutes.toString(), agg.sessionCount.toString())
                            }
                    ) {
                        Text(
                            text = if (agg.activeMinutes > 0) "${agg.activeMinutes}m" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (isSelected) 20.dp else 16.dp)
                                .height((70 * animatedRatio).dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        agg.activeMinutes > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                                .then(
                                    if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                    else Modifier
                                )
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.notes_export_close))
            }
        }
    }
}

