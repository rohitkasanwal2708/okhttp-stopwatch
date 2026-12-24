package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.internal.report.outcomeNote
import io.github.rohitkasanwal2708.stopwatch.internal.report.responsePath
import io.github.rohitkasanwal2708.stopwatch.internal.report.serverTimingText
import io.github.rohitkasanwal2708.stopwatch.internal.report.sizeText
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingDetailsViewModel
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType
import java.util.Locale
import kotlin.math.roundToInt

/** Where one call's time went: the total, one split bar, then a bar per step on the same scale. */
@Composable
internal fun CallGraphCard(
    call: ApiCallTiming,
    action: @Composable () -> Unit = {},
) {
    val steps = call.steps
    GraphCard {
        Headline(
            title = call.api,
            millis = steps.total,
            note = listOfNotNull(apiCallNotes(call), call.network).joinToString("  ·  "),
            noteColor = if (call.isFailed) ProfilerColors.error else ProfilerColors.textSecondary,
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
    summary: ApiTimingSummary,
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
        stringResource(R.string.httpstopwatch_call_more, ApiTimingDetailsViewModel.EXTRA_CALLS)
    } else {
        stringResource(R.string.httpstopwatch_calling, extraCall, ApiTimingDetailsViewModel.EXTRA_CALLS)
    },
    isEnabled = isEnabled,
    onClick = onClick,
)

/** The calls that ran at the same time on one time line; [shown] is the one this page is about. */
@Composable
internal fun RunningTogetherCard(
    calls: List<ApiCallTiming>,
    shown: ApiCallTiming,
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
                    color = if (isShown) ProfilerColors.accent else ProfilerColors.inactive,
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
    style = ProfilerType.bodySmallSemiBold,
    color = if (isEnabled) ProfilerColors.accent else ProfilerColors.textSecondary,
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
            .background(ProfilerColors.surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

@Composable
internal fun CardTitle(text: String) =
    Text(text = text, style = ProfilerType.bodySmallMedium, color = ProfilerColors.textLabel)

@Composable
internal fun Headline(
    title: String,
    millis: Double?,
    note: String,
    noteColor: Color = ProfilerColors.textSecondary,
    figure: String = shortMillis(millis),
    action: @Composable () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CardTitle(title)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = figure,
                style = ProfilerType.heading1SemiBold,
                color = ProfilerColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            action()
        }
        Text(text = note, style = ProfilerType.labelSmallMedium, color = noteColor)
    }
}

@Composable
private fun Stat(
    @StringRes label: Int,
    millis: Double?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = stringResource(label), style = ProfilerType.labelSmallMedium, color = ProfilerColors.textSecondary)
        Text(text = shortMillis(millis), style = ProfilerType.heading5Medium, color = ProfilerColors.textPrimary)
    }
}

/** Connection, request and app code side by side; the group rows under it are its legend. */
@Composable
private fun SplitBar(steps: ApiTimingSteps) {
    val parts = GROUPS.mapNotNull { group -> group.millis(steps)?.takeIf { it > 0 }?.let { it to colorOf(group) } }
    Canvas(modifier = Modifier.fillMaxWidth().height(SPLIT_BAR_HEIGHT).clip(RoundedCornerShape(BAR_RADIUS))) {
        val gap = PART_GAP.toPx()
        val width = size.width - gap * (parts.size - 1)
        val sum = parts.sumOf { it.first }
        var start = 0f
        parts.forEach { (millis, color) ->
            val partWidth = (width * (millis / sum)).toFloat()
            drawRect(color, topLeft = Offset(start, 0f), size = Size(partWidth, size.height))
            start += partWidth + gap
        }
    }
}

/** One step over many calls: the average in figures and as the solid bar, the fastest and slowest under it. */
@Composable
private fun RangeRow(
    stats: StepStats,
    scale: Double,
    label: String = stats.step.label,
    note: String? = null,
    dot: Color? = null,
) {
    val average = stats.average
    val min = stats.min
    val max = stats.max
    if (average == null || min == null || max == null) {
        RowLabel(label = label, value = shortMillis(null), note = note, dot = dot)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
        RowLabel(label = label, value = shortMillis(average), note = note, dot = dot)
        TimeBar(
            average = average / scale,
            color = colorOf(stats.step),
            min = min / scale,
            max = max / scale,
            maxColor = lightColorOf(stats.step),
        )
        TimingNote(stringResource(R.string.httpstopwatch_graph_range, shortMillis(min), shortMillis(max)))
    }
}

@Composable
internal fun RowLabel(
    label: String,
    value: String,
    note: String? = null,
    dot: Color? = null,
) {
    val isGroup = dot != null
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) Box(modifier = Modifier.padding(end = 8.dp).size(10.dp).background(dot, CircleShape))
        Text(
            text = label,
            style = if (isGroup) ProfilerType.bodySmallSemiBold else ProfilerType.bodySmallMedium,
            color = if (isGroup) ProfilerColors.textPrimary else ProfilerColors.textLabel,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (note != null) {
            Text(
                text = note,
                style = ProfilerType.bodySmallMedium,
                color = ProfilerColors.textSecondary,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
        Text(
            text = value,
            style = if (isGroup) ProfilerType.bodySmallSemiBold else ProfilerType.bodySmallMedium,
            color = ProfilerColors.textPrimary,
        )
    }
}

/**
 * Solid up to [average], light up to [max], with a notch at [min], all as parts of the full width.
 * The row's text carries the same values, so the drawing needs no description.
 */
@Composable
internal fun TimeBar(
    average: Double,
    color: Color,
    min: Double = average,
    max: Double = average,
    maxColor: Color = color,
) {
    Canvas(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        drawBar(width = size.width, color = ProfilerColors.track)
        // A step of a few milliseconds still has to be seen.
        fun widthOf(part: Double) = (size.width * part).toFloat().coerceIn(MIN_BAR_WIDTH.toPx(), size.width)
        if (max > average) drawBar(width = widthOf(max), color = maxColor)
        drawBar(width = widthOf(average), color = color)
        val notch = widthOf(min)
        val room = NOTCH_WIDTH.toPx() * 2
        if (notch > room && notch < widthOf(average) - room) {
            drawRect(ProfilerColors.surface, topLeft = Offset(notch, 0f), size = Size(NOTCH_WIDTH.toPx(), size.height))
        }
    }
}

/** A bar that starts where its call started, as parts of the full width. */
@Composable
internal fun SpanBar(
    from: Double,
    to: Double,
    color: Color,
) {
    val track = ProfilerColors.track
    Canvas(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        val radius = CornerRadius(BAR_RADIUS.toPx())
        drawRoundRect(track, cornerRadius = radius)
        val width = (size.width * (to - from)).toFloat().coerceAtLeast(BAR_HEIGHT.toPx())
        val left = (size.width * from).toFloat().coerceAtMost(size.width - width)
        drawRoundRect(color, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = radius)
    }
}

/** Square where it starts; the end that carries the value is rounded. */
private fun DrawScope.drawBar(
    width: Float,
    color: Color,
) {
    val radius = CornerRadius(minOf(BAR_RADIUS.toPx(), width))
    val bar = RoundRect(rect = Rect(Offset.Zero, Size(width, size.height)), topRight = radius, bottomRight = radius)
    drawPath(Path().apply { addRoundRect(bar) }, color)
}

/** One colour per group, shared by the steps inside it; the total across APIs takes the request's navy. */
@Composable
private fun colorOf(step: TimingStep): Color {
    return when (groupOf(step)) {
        TimingStep.CONNECTION -> ProfilerColors.chartConnection
        TimingStep.APP_CODE -> ProfilerColors.chartAppCode
        else -> ProfilerColors.accent
    }
}

@Composable
private fun lightColorOf(step: TimingStep): Color {
    return when (groupOf(step)) {
        TimingStep.CONNECTION -> ProfilerColors.chartConnectionLight
        TimingStep.APP_CODE -> ProfilerColors.chartAppCodeLight
        else -> ProfilerColors.chartRequestLight
    }
}

/** The steps are listed under their group, so a step's group is the last one before it. */
private fun groupOf(step: TimingStep): TimingStep = GROUPS.lastOrNull { it <= step } ?: TimingStep.TOTAL

private fun stepsIn(group: TimingStep): List<TimingStep> = TimingStep.entries.filter { it !in GROUPS && groupOf(it) == group }

/** Whole milliseconds read faster; the Numbers view has the exact value. */
internal fun shortMillis(value: Double?): String =
    when {
        value == null -> "-"
        value < ONE_DECIMAL_BELOW -> String.format(Locale.US, "%.1f ms", value)
        else -> String.format(Locale.US, "%,.0f ms", value)
    }

@Preview(widthDp = 360)
@Composable
private fun TimingGraphsPreview() {
    val steps =
        ApiTimingSteps(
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
    ProfilerTheme {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CallGraphCard(
                ApiCallTiming(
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
                ApiTimingSummary(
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

private val GROUPS = listOf(TimingStep.CONNECTION, TimingStep.REQUEST, TimingStep.APP_CODE)
private const val PERCENT = 100
private const val ONE_DECIMAL_BELOW = 9.95
private val BUTTON_RADIUS = 8.dp
internal val STEP_GAP = 14.dp
internal val BAR_GAP = 6.dp
private val SPLIT_BAR_HEIGHT = 16.dp
internal val BAR_HEIGHT = 8.dp
internal val BAR_RADIUS = 4.dp
private val MIN_BAR_WIDTH = 2.dp
private val PART_GAP = 2.dp
private val NOTCH_WIDTH = 2.dp
