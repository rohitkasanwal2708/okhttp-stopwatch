package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.report.TimingLine
import io.github.rohitkasanwal2708.stopwatch.internal.report.formatMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingNote
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

@Composable
internal fun NumberCards(state: CallDetailsUiState) {
    state.call?.let { call ->
        TimingCard(title = call.api) {
            // Long-press copies a line, for a bug report.
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(LINE_GAP)) {
                    state.lines.forEach { DetailLine(it) }
                }
            }
        }
    }
    state.summary?.let { SummaryCard(title = R.string.httpstopwatch_details_summary_title, summary = it) }
    state.allApisSummary?.let { SummaryCard(title = R.string.httpstopwatch_details_all_title, summary = it) }
    if (state.totalsByApi.isNotEmpty()) TotalsByApiCard(state.totalsByApi)
}

@Composable
private fun SummaryCard(
    @StringRes title: Int,
    summary: ApiSummary,
) {
    TimingCard(title = stringResource(title)) {
        TimingNote(stringResource(R.string.httpstopwatch_details_summary_calls, summary.countedCalls, summary.newConnections))
        TimingNote(medianText(summary))
        SummaryHeader(R.string.httpstopwatch_details_step)
        summary.steps.forEach { StatsRow(label = it.step.label, stats = it, depth = it.step.depth) }
    }
}

/** Every API against the others by total time, the slowest first. */
@Composable
private fun TotalsByApiCard(totals: List<ApiTotalStats>) {
    TimingCard(title = stringResource(R.string.httpstopwatch_details_each_title)) {
        SummaryHeader(R.string.httpstopwatch_details_each_label)
        totals.forEach { api ->
            StatsRow(
                label = stringResource(R.string.httpstopwatch_details_each_calls, api.api, api.countedCalls),
                stats = api.total,
                depth = PLAIN_DEPTH,
                isIndented = false,
            )
        }
    }
}

@Composable
private fun SummaryHeader(@StringRes label: Int) =
    SummaryRow(
        label = stringResource(label),
        average = stringResource(R.string.httpstopwatch_details_average),
        min = stringResource(R.string.httpstopwatch_details_min),
        max = stringResource(R.string.httpstopwatch_details_max),
        depth = 0,
    )

@Composable
private fun StatsRow(
    label: String,
    stats: StepStats,
    depth: Int,
    isIndented: Boolean = true,
) = SummaryRow(
    label = label,
    average = stats.average.withoutUnit(),
    min = stats.min.withoutUnit(),
    max = stats.max.withoutUnit(),
    depth = depth,
    isIndented = isIndented,
)

@Composable
private fun DetailLine(line: TimingLine) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = line.label,
            style = lineStyle(line.depth),
            color = StopwatchColors.textSecondary,
            modifier = Modifier.width(LABEL_WIDTH).padding(start = indent(line.depth)),
        )
        Text(
            text = line.value,
            style = lineStyle(line.depth),
            color = StopwatchColors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    average: String,
    min: String,
    max: String,
    depth: Int,
    isIndented: Boolean = true,
) {
    Row {
        Text(
            text = label,
            style = lineStyle(depth),
            color = StopwatchColors.textSecondary,
            modifier = Modifier.weight(1f).padding(start = if (isIndented) indent(depth) else 0.dp, end = 4.dp),
        )
        listOf(average, min, max).forEach { value ->
            Text(
                text = value,
                style = lineStyle(depth),
                color = StopwatchColors.textPrimary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(NUMBER_WIDTH),
            )
        }
    }
}

@Composable
private fun medianText(summary: ApiSummary): String {
    val median = stringResource(R.string.httpstopwatch_details_median, formatMillis(summary.median))
    val ninety = summary.ninetyPercentUnder ?: return median
    return median + "  ·  " + stringResource(R.string.httpstopwatch_details_ninety, formatMillis(ninety))
}

/** The groups (total, connection, request, app code) stand out from the steps inside them. */
@Composable
private fun lineStyle(depth: Int): TextStyle =
    if (depth < PLAIN_DEPTH) StopwatchType.labelSmallBold else StopwatchType.labelSmallMedium

private fun indent(depth: Int): Dp = 10.dp * depth

private fun Double?.withoutUnit(): String = formatMillis(this).removeSuffix(" ms")

private val LINE_GAP = 6.dp

private val LABEL_WIDTH = 140.dp

private val NUMBER_WIDTH = 56.dp
