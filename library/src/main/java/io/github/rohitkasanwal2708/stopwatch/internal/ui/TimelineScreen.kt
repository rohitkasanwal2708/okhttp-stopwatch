package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchRepository
import io.github.rohitkasanwal2708.stopwatch.internal.model.Mark
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepTimes
import io.github.rohitkasanwal2708.stopwatch.internal.report.CallGroup
import io.github.rohitkasanwal2708.stopwatch.internal.report.callGroups
import io.github.rohitkasanwal2708.stopwatch.internal.report.formatStartTime
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_GAP
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_HEIGHT
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_RADIUS
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.GraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.Headline
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.StopwatchPage
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.RowLabel
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TextButton
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingNote
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.isFailed
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.shortMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.singleClickable
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/**
 * The calls of one group on one time line: what a screen costs when it opens, and which calls
 * wait for each other. Worked out from the kept calls when the page is shown; nothing extra is
 * recorded for it.
 */
@Composable
internal fun TimelineScreen(
    repository: StopwatchRepository,
    tabs: @Composable () -> Unit,
    onOpenCall: (callId: Long) -> Unit,
    onNavigateBack: () -> Unit,
) {
    // After the system restored the app straight onto this page, nothing has asked for the saved calls yet.
    val calls by repository.calls.collectAsStateWithLifecycle()
    val callGroups = remember(calls) { calls.callGroups(repository.marks()) }
    // Null follows the latest group. An earlier one is held by its id, so new calls do not move the page.
    var shownId by rememberSaveable { mutableStateOf<Long?>(null) }
    val index = callGroups.indexOfFirst { it.id == shownId }.coerceAtLeast(0)
    StopwatchPage(tabs = tabs, onBack = onNavigateBack) {
        TimelineContent(
            callGroups = callGroups,
            index = index,
            onShow = { shownId = if (it == 0) null else callGroups[it].id },
            onOpenCall = onOpenCall,
        )
    }
}

@Composable
private fun TimelineContent(
    callGroups: List<CallGroup>,
    index: Int,
    onShow: (index: Int) -> Unit,
    onOpenCall: (callId: Long) -> Unit,
) {
    val group = callGroups.getOrNull(index)
    if (group == null) {
        Text(
            text = stringResource(R.string.httpstopwatch_list_empty),
            style = StopwatchType.bodySmallMedium,
            color = StopwatchColors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        )
        return
    }
    GraphCard {
        Headline(
            title = group.label ?: stringResource(if (index == 0) R.string.httpstopwatch_timeline_latest else R.string.httpstopwatch_timeline_earlier_title),
            millis = group.lengthMillis.toDouble(),
            note = summaryOf(group),
        )
        Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
            Legend()
            Axis(lengthMillis = group.lengthMillis)
        }
        group.calls.forEach { call ->
            Column(
                modifier = Modifier.fillMaxWidth().singleClickable { onOpenCall(call.id) },
                verticalArrangement = Arrangement.spacedBy(BAR_GAP),
            ) {
                RowLabel(
                    label = call.api,
                    value = shortMillis(call.steps.total),
                    note = (call.error ?: call.httpStatus?.toString()).takeIf { call.isFailed },
                )
                WaterfallBar(call = call, group = group)
            }
        }
        if (callGroups.size > 1) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    text = stringResource(R.string.httpstopwatch_timeline_earlier),
                    isEnabled = index < callGroups.lastIndex,
                    onClick = { onShow(index + 1) },
                )
                Text(
                    text = stringResource(R.string.httpstopwatch_timeline_position, callGroups.size - index, callGroups.size),
                    style = StopwatchType.labelSmallMedium,
                    color = StopwatchColors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.httpstopwatch_timeline_later),
                    isEnabled = index > 0,
                    onClick = { onShow(index - 1) },
                )
            }
        }
    }
    TimingNote(stringResource(R.string.httpstopwatch_timeline_note))
    if (group.label == null) TimingNote(stringResource(R.string.httpstopwatch_timeline_mark_hint))
}

/** "6 calls  ·  up to 4 at the same time  ·  started 14:02:11.482". */
@Composable
private fun summaryOf(group: CallGroup): String =
    listOf(
        pluralStringResource(R.plurals.httpstopwatch_timeline_calls, group.calls.size, group.calls.size),
        if (group.atTheSameTime > 1) {
            stringResource(R.string.httpstopwatch_timeline_together, group.atTheSameTime)
        } else {
            stringResource(R.string.httpstopwatch_timeline_one_at_a_time)
        },
        stringResource(R.string.httpstopwatch_timeline_started, formatStartTime(group.startedAtMillis)),
    ).joinToString("  ·  ")

/** The three colours of a bar, the same as on the details page. A failed call is red and says so in its row. */
@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(StopwatchColors.chartConnection, R.string.httpstopwatch_timeline_legend_connection)
        LegendItem(StopwatchColors.accent, R.string.httpstopwatch_timeline_legend_request)
        LegendItem(StopwatchColors.chartAppCode, R.string.httpstopwatch_timeline_legend_app_code)
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.padding(end = 5.dp).size(8.dp).background(color, CircleShape))
        Text(text = stringResource(label), style = StopwatchType.labelSmallMedium, color = StopwatchColors.textSecondary)
    }
}

/** Start, middle and end of the group, over the bars. */
@Composable
private fun Axis(lengthMillis: Long) {
    Row(modifier = Modifier.fillMaxWidth()) {
        listOf(0.0 to TextAlign.Start, lengthMillis / 2.0 to TextAlign.Center, lengthMillis.toDouble() to TextAlign.End).forEach { (millis, align) ->
            Text(
                text = if (millis == 0.0) "0" else shortMillis(millis),
                style = StopwatchType.labelSmallMedium,
                color = StopwatchColors.textSecondary,
                textAlign = align,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * One call on the group's time line. It starts where the call started and is split, in order, into
 * the app's code before the request, the new connection if one was opened, the request itself and
 * the app's code after it. A failed call is one red bar. The row's text carries the total.
 */
@Composable
private fun WaterfallBar(
    call: CallTiming,
    group: CallGroup,
) {
    val steps = call.steps
    val parts =
        if (call.isFailed) {
            listOf(steps.total to StopwatchColors.error)
        } else {
            val connection = steps.connection ?: 0.0
            listOf(
                steps.beforeRequest to StopwatchColors.chartAppCode,
                connection to StopwatchColors.chartConnection,
                steps.request to StopwatchColors.accent,
                (steps.total - steps.beforeRequest - connection - steps.request).coerceAtLeast(0.0) to StopwatchColors.chartAppCode,
            )
        }
    val track = StopwatchColors.track
    val length = group.lengthMillis.toDouble()
    val from = (call.startedAtMillis - group.startedAtMillis) / length
    Canvas(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        val radius = CornerRadius(BAR_RADIUS.toPx())
        drawRoundRect(track, cornerRadius = radius)
        if (size.width <= BAR_HEIGHT.toPx()) return@Canvas
        // A call of a few milliseconds still has to be seen.
        val width = (size.width * (steps.total / length)).toFloat().coerceIn(BAR_HEIGHT.toPx(), size.width)
        val start = (size.width * from).toFloat().coerceIn(0f, size.width - width)
        val sum = parts.sumOf { it.first }.coerceAtLeast(MIN_MILLIS)
        // The parts are cut to the rounded shape of the whole bar.
        val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset(start, 0f), Size(width, size.height)), radius)) }
        clipPath(shape) {
            var left = start
            parts.forEach { (millis, color) ->
                val partWidth = (width * (millis / sum)).toFloat()
                if (partWidth > 0f) drawRect(color, topLeft = Offset(left, 0f), size = Size(partWidth, size.height))
                left += partWidth
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun TimelineContentPreview() {
    fun call(
        id: Long,
        api: String,
        steps: StepTimes,
    ) = CallTiming(
        id = id,
        startedAtMillis = id,
        api = api,
        httpStatus = 200,
        error = null,
        hadTokenRefresh = false,
        connection = "h2, TLSv1.3",
        url = "",
        steps = steps,
    )
    val calls =
        listOf(
            call(0, "POST /v1/home", StepTimes(dns = 20.0, connect = 60.0, tls = 80.0, wait = 400.0, beforeRequest = 12.0, afterAnswer = 8.0, total = 600.0)),
            call(30, "GET /v1/wallet", StepTimes(wait = 310.0, beforeRequest = 170.0, afterAnswer = 6.0, total = 490.0)),
            call(40, "GET /v1/streaks", StepTimes(wait = 520.0, beforeRequest = 175.0, afterAnswer = 9.0, total = 710.0)),
            call(700, "GET /v1/rewards", StepTimes(wait = 280.0, beforeRequest = 4.0, afterAnswer = 5.0, total = 300.0)),
        )
    StopwatchTheme {
        Column(modifier = Modifier.background(StopwatchColors.page).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TimelineContent(callGroups = calls.callGroups(listOf(Mark(atMillis = 0, label = "Home opened"))), index = 0, onShow = {}, onOpenCall = {})
        }
    }
}

private const val MIN_MILLIS = 0.001
