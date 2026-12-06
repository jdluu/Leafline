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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.res.pluralStringResource
import java.util.Locale
import java.time.format.TextStyle
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow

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
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.WEEK) }
    var history by remember { mutableStateOf<ReadingHistory?>(null) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        todayStats = viewModel.getTodayAggregate()
    }
    LaunchedEffect(period) {
        selectedIndex = null
        history = viewModel.getReadingHistory(period)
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
                text = stringResource(R.string.reading_insights_history),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(Spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                HistoryPeriod.entries.forEach { option ->
                    FilterChip(
                        selected = period == option,
                        onClick = { period = option },
                        label = { Text(stringResource(option.labelRes)) }
                    )
                }
            }

            val shown = history
            if (shown != null && shown.period == period) {
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    InsightMetric(
                        value = formatReadingDuration(shown.total.activeDurationMillis, stringRes),
                        label = stringResource(R.string.book_detail_time_read),
                        modifier = Modifier.weight(1f)
                    )
                    InsightMetric(
                        value = "${shown.booksFinished}",
                        label = stringResource(R.string.reading_insights_books_finished),
                        modifier = Modifier.weight(1f)
                    )
                    InsightMetric(
                        value = "${shown.total.booksOpened}",
                        label = stringResource(R.string.reading_insights_books_opened),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = pluralStringResource(R.plurals.reading_insights_total_across_sessions, shown.total.sessionCount, formatReadingDuration(shown.total.activeDurationMillis, stringRes), shown.total.sessionCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.md))
                HistoryChart(
                    history = shown,
                    selectedIndex = selectedIndex,
                    onSelect = { selectedIndex = if (selectedIndex == it) null else it }
                )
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

private val HistoryPeriod.labelRes: Int
    get() = when (this) {
        HistoryPeriod.WEEK -> R.string.reading_insights_period_week
        HistoryPeriod.MONTH -> R.string.reading_insights_period_month
        HistoryPeriod.YEAR -> R.string.reading_insights_period_year
        HistoryPeriod.ALL_TIME -> R.string.reading_insights_period_all_time
    }

/** The short label under a bar: a weekday, a day of the month, a month, or a year. */
private fun barLabel(history: ReadingHistory, index: Int, locale: Locale): String {
    val start = history.buckets[index].start
    return when (history.step) {
        HistoryStep.DAY -> if (history.period == HistoryPeriod.WEEK) {
            start.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        } else {
            // Thirty bars have room for a date on every fifth, counting back from today.
            if ((history.buckets.lastIndex - index) % 5 == 0) start.dayOfMonth.toString() else ""
        }
        HistoryStep.MONTH -> start.month.getDisplayName(TextStyle.NARROW, locale)
        HistoryStep.YEAR -> start.year.toString()
    }
}

/** The full name of a bar, for the detail card and the screen reader. */
private fun bucketName(history: ReadingHistory, index: Int, locale: Locale): String {
    val start = history.buckets[index].start
    return when (history.step) {
        HistoryStep.DAY -> start.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        HistoryStep.MONTH -> "${start.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)} ${start.year}"
        HistoryStep.YEAR -> start.year.toString()
    }
}

@Composable
private fun HistoryChart(
    history: ReadingHistory,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit
) {
    val stringRes = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val reduceMotion = rememberReduceMotion()

    AnimatedVisibility(
        visible = selectedIndex != null,
        enter = leaflineEnterTransition(reduceMotion),
        exit = leaflineExitTransition(reduceMotion)
    ) {
        selectedIndex?.takeIf { it in history.buckets.indices }?.let { index ->
            val aggregate = history.buckets[index].aggregate
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.xs)
            ) {
                Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                    Text(
                        text = bucketName(history, index, locale),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = pluralStringResource(R.plurals.reading_insights_session_count, aggregate.sessionCount, formatReadingDuration(aggregate.activeDurationMillis, stringRes), aggregate.sessionCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }

    val maxMillis = (history.buckets.maxOfOrNull { it.aggregate.activeDurationMillis } ?: 0L)
        .coerceAtLeast(15 * 60_000L)
    // Seven bars have room for their figure; more rely on the detail card.
    val showValues = history.buckets.size <= 7
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        history.buckets.forEachIndexed { index, bucket ->
            val aggregate = bucket.aggregate
            val isSelected = selectedIndex == index
            val isCurrent = index == history.buckets.lastIndex
            val targetRatio = (aggregate.activeDurationMillis.toFloat() / maxMillis.toFloat()).coerceIn(0.04f, 1f)
            val animatedRatio by animateFloatAsState(
                targetValue = targetRatio,
                animationSpec = leaflineTween(400, reduceMotion),
                label = "historyBarHeight"
            )
            val name = bucketName(history, index, locale)
            val sessions = pluralStringResource(R.plurals.reading_insights_session_count, aggregate.sessionCount, formatReadingDuration(aggregate.activeDurationMillis, stringRes), aggregate.sessionCount)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // No clip: a date may draw wider than its thin bar, over empty neighbours.
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(index) }
                    .padding(vertical = 4.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$name, $sessions"
                        selected = isSelected
                    }
            ) {
                if (showValues) {
                    Text(
                        text = if (aggregate.activeDurationMillis > 0L) formatReadingDuration(aggregate.activeDurationMillis, stringRes) else "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected || isCurrent) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (history.buckets.size > 12) 0.8f else 0.6f)
                        .height((90 * animatedRatio).dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(
                            when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                aggregate.activeDurationMillis > 0L -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                        .then(
                            if (isCurrent) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                            else Modifier
                        )
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = barLabel(history, index, locale),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Visible,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
