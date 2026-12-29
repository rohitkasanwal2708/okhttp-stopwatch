package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepTimes
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.internal.report.outcomeNote
import io.github.rohitkasanwal2708.stopwatch.internal.report.responsePath
import io.github.rohitkasanwal2708.stopwatch.internal.report.serverTimingText
import io.github.rohitkasanwal2708.stopwatch.internal.report.sizeText
import io.github.rohitkasanwal2708.stopwatch.internal.ui.CallDetailsViewModel
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType
import kotlin.math.roundToInt

/** Where one call's time went: the total, one split bar, then a bar per step on the same scale. */
@Composable
internal fun CallGraphCard(
    call: CallTiming,
    action: @Composable () -> Unit = {},
) {
    val steps = call.steps
    GraphCard {
        Headline(
            title = call.api,
            millis = steps.total,
            note = listOfNotNull(apiCallNotes(call), call.network).joinToString("  ·  "),
            noteColor = if (call.isFailed) StopwatchColors.error else StopwatchColors.textSecondary,
            action = action,
        )
        // Only when something was special: a failure and where, the cache, redirects, retries.
        call.outcomeNote()?.let { TimingNote(it) }
        SplitBar(steps)
        GROUPS.forEach { group ->
            val millis = group.millis(steps)
            Column(verticalArrangement = Arrangement.spacedBy(STEP_GAP)) {
                RowLabel(
                    label = group.label,
                    value = millis?.let(::shortMillis) ?: stringResource(R.string.httpstopwatch_graph_no_connection),
                    note = millis?.let { stringResource(R.string.httpstopwatch_graph_share, (it / steps.total * PERCENT).roundToInt()) },
                    dot = colorOf(group),
                )
                stepsIn(group).forEach { step ->
                    step.millis(steps)?.let { stepMillis ->
                        Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                            RowLabel(
                                label = step.label,
                                value = shortMillis(stepMillis),
                                note = call.sizeText()?.takeIf { step == TimingStep.DOWNLOAD },
                            )
                            TimeBar(average = stepMillis / steps.total, color = colorOf(step))
                            if (step == TimingStep.WAIT) {
                                call.serverTimingText()?.let { TimingNote(stringResource(R.string.httpstopwatch_graph_server_timing, it)) }
                            }
                        }
                    }
                }
            }
        }
        call.responsePath()?.let { TimingNote(stringResource(R.string.httpstopwatch_graph_response_path, it)) }
    }
}

/** The average as the headline with the fastest and slowest call, then a bar per group; the steps open on a tap. */
@Composable
internal fun SummaryGraphCard(
    @StringRes title: Int,
    summary: ApiSummary,
    action: @Composable () -> Unit = {},
) {
    var showsSteps by rememberSaveable { mutableStateOf(false) }
    val total = summary.steps.first { it.step == TimingStep.TOTAL }
    GraphCard {
        Headline(
            title = stringResource(title),
            millis = total.average,
            note = stringResource(R.string.httpstopwatch_details_summary_calls, summary.countedCalls, summary.newConnections),
        )
        if (summary.countedCalls > 0) {
            Row {
                Stat(label = R.string.httpstopwatch_graph_fastest, millis = total.min, modifier = Modifier.weight(1f))
                Stat(label = R.string.httpstopwatch_graph_median, millis = summary.median, modifier = Modifier.weight(1f))
                summary.ninetyPercentUnder?.let {
                    Stat(label = R.string.httpstopwatch_graph_ninety, millis = it, modifier = Modifier.weight(1f))
                }
                Stat(label = R.string.httpstopwatch_graph_slowest, millis = total.max, modifier = Modifier.weight(1f))
            }
            val scale = GROUPS.maxOf { group -> summary.steps.first { it.step == group }.max ?: 0.0 }
            GROUPS.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(STEP_GAP)) {
                    RangeRow(
                        stats = summary.steps.first { it.step == group },
                        scale = scale,
                        // Fewer calls than the headline, so the three groups need not add up to it.
                        note =
                        stringResource(R.string.httpstopwatch_graph_connection_calls, summary.newConnections, summary.countedCalls)
                            .takeIf { group == TimingStep.CONNECTION },
                        dot = colorOf(group),
                    )
                    if (showsSteps) {
                        stepsIn(group).forEach { step -> RangeRow(stats = summary.steps.first { it.step == step }, scale = scale) }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    text = stringResource(if (showsSteps) R.string.httpstopwatch_graph_hide_steps else R.string.httpstopwatch_graph_show_steps),
                    onClick = { showsSteps = !showsSteps },
                )
                action()
            }
        } else {
            action()
        }
    }
}

/** Sends the API once more; it sits beside the total because that is the number it changes. */
@Composable
internal fun CallAgainButton(
    isCalling: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
) = TextButton(
    text = stringResource(if (isCalling) R.string.httpstopwatch_calling_again else R.string.httpstopwatch_call_again),
    isEnabled = isEnabled,
    onClick = onClick,
)

/** Calls the API a few more times, so the averages stand on more than a call or two. */
@Composable
internal fun CallMoreButton(
    extraCall: Int?,
    isEnabled: Boolean,
    onClick: () -> Unit,
) = TextButton(
    text =
    if (extraCall == null) {
        stringResource(R.string.httpstopwatch_call_more, CallDetailsViewModel.EXTRA_CALLS)
    } else {
        stringResource(R.string.httpstopwatch_calling, extraCall, CallDetailsViewModel.EXTRA_CALLS)
    },
    isEnabled = isEnabled,
    onClick = onClick,
)

/** The calls that ran at the same time on one time line; [shown] is the one this page is about. */
@Composable
internal fun RunningTogetherCard(
    calls: List<CallTiming>,
    shown: CallTiming,
) {
    val start = calls.minOf { it.startedAtMillis }
    val length = (calls.maxOf { it.endedAtMillis } - start).coerceAtLeast(1).toDouble()
    GraphCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardTitle(stringResource(R.string.httpstopwatch_together_title))
            TimingNote(stringResource(R.string.httpstopwatch_together_note))
        }
        calls.forEach { call ->
            val isShown = call.id == shown.id
            Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                RowLabel(label = call.api, value = shortMillis(call.steps.total))
                SpanBar(
                    from = (call.startedAtMillis - start) / length,
                    to = (call.endedAtMillis - start) / length,
                    color = if (isShown) StopwatchColors.accent else StopwatchColors.inactive,
                )
            }
        }
    }
}

@Composable
internal fun TextButton(
    text: String,
    onClick: () -> Unit,
    isEnabled: Boolean = true,
) = Text(
    text = text,
    style = StopwatchType.bodySmallSemiBold,
    color = if (isEnabled) StopwatchColors.accent else StopwatchColors.textSecondary,
    modifier =
    Modifier
        .clip(RoundedCornerShape(BUTTON_RADIUS))
        .clickable(enabled = isEnabled, onClick = onClick)
        .padding(vertical = 14.dp),
)

/** Every API against the others by total time, the slowest average first. */
@Composable
internal fun TotalsGraphCard(totals: List<ApiTotalStats>) {
    val scale = totals.maxOf { it.total.max ?: 0.0 }
    GraphCard {
        CardTitle(stringResource(R.string.httpstopwatch_details_each_title))
        totals.forEach { api ->
            RangeRow(
                stats = api.total,
                scale = scale,
                label = stringResource(R.string.httpstopwatch_details_each_calls, api.api, api.countedCalls),
            )
        }
    }
}

/** What the light part and the notch of a bar mean, once above the averages. */
@Composable
internal fun GraphLegend() = TimingNote(stringResource(R.string.httpstopwatch_graph_legend))

@Composable
internal fun GraphCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(StopwatchColors.surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

@Composable
internal fun CardTitle(text: String) =
    Text(text = text, style = StopwatchType.bodySmallMedium, color = StopwatchColors.textLabel)

@Composable
internal fun Headline(
    title: String,
    millis: Double?,
    note: String,
    noteColor: Color = StopwatchColors.textSecondary,
    figure: String = shortMillis(millis),
    action: @Composable () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CardTitle(title)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = figure,
                style = StopwatchType.heading1SemiBold,
                color = StopwatchColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            action()
        }
        Text(text = note, style = StopwatchType.labelSmallMedium, color = noteColor)
    }
}

@Preview(widthDp = 360)
@Composable
private fun TimingGraphsPreview() {
    val steps =
        StepTimes(
            dns = 21.0,
            connect = 60.0,
            tls = 74.0,
            send = 4.0,
            wait = 413.0,
            download = 12.0,
            beforeRequest = 38.0,
            afterAnswer = 22.0,
            total = 660.0,
        )
    StopwatchTheme {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CallGraphCard(
                CallTiming(
                    id = 1,
                    startedAtMillis = 0,
                    api = "POST /v1/home",
                    httpStatus = 200,
                    error = null,
                    hadTokenRefresh = false,
                    connection = "h2, TLSv1.3",
                    url = "",
                    steps = steps,
                ),
            )
            SummaryGraphCard(
                title = R.string.httpstopwatch_details_summary_title,
                summary =
                ApiSummary(
                    countedCalls = 12,
                    newConnections = 3,
                    steps =
                    TimingStep.entries.map { step ->
                        val millis = step.millis(steps) ?: 0.0
                        StepStats(step = step, average = millis, min = millis * 0.7, max = millis * 1.6)
                    },
                    median = 610.0,
                    ninetyPercentUnder = 940.0,
                ),
            )
        }
    }
}

private const val PERCENT = 100

internal const val ONE_DECIMAL_BELOW = 9.95

private val BUTTON_RADIUS = 8.dp
