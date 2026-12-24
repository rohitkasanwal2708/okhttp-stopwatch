package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohitkasanwal2708.stopwatch.internal.report.Hint
import io.github.rohitkasanwal2708.stopwatch.internal.report.hints
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingCard
import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.report.Insights
import io.github.rohitkasanwal2708.stopwatch.internal.report.TimePart
import io.github.rohitkasanwal2708.stopwatch.internal.report.formatSize
import io.github.rohitkasanwal2708.stopwatch.internal.report.insights
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_GAP
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_RADIUS
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CardTitle
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.GraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.Headline
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ProfilerPage
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.RowLabel
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.STEP_GAP
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimeBar
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingNote
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.shortMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType
import kotlin.math.roundToInt

/**
 * All kept calls looked at together: where the time goes, the slowest APIs, what failed, how well
 * connections are reused and how much was downloaded. Worked out when the page is shown.
 */
@Composable
internal fun InsightsScreen(
    repository: ProfilerRepository,
    tabs: @Composable () -> Unit,
    onNavigateBack: () -> Unit,
) {
    // After the system restored the app straight onto this page, nothing has asked for the saved calls yet.
    val calls by repository.calls.collectAsStateWithLifecycle()
    val insights = remember(calls) { calls.insights() }
    val hints = remember(calls) { calls.hints() }
    ProfilerPage(tabs = tabs, onBack = onNavigateBack) { InsightsContent(insights, hints) }
}

@Composable
private fun InsightsContent(
    insights: Insights,
    hints: List<Hint> = emptyList(),
) {
    if (insights.calls == 0) {
        Text(
            text = stringResource(R.string.httpstopwatch_list_empty),
            style = ProfilerType.bodySmallMedium,
            color = ProfilerColors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        )
        return
    }
    TimeSharesCard(insights)
    HintsCard(hints)
    if (insights.slowest.isNotEmpty()) SlowestCard(insights)
    FailuresCard(insights)
    ConnectionsCard(insights)
    if (insights.callsWithSize > 0) DataCard(insights)
}

/** What stands out in the kept calls, the most costly first. */
@Composable
private fun HintsCard(hints: List<Hint>) {
    TimingCard(title = stringResource(R.string.httpstopwatch_hints_title)) {
        if (hints.isEmpty()) TimingNote(stringResource(R.string.httpstopwatch_hints_none))
        hints.forEach { hint ->
            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = hint.title, style = ProfilerType.bodySmallMedium, color = ProfilerColors.textPrimary)
                Text(text = hint.detail, style = ProfilerType.labelSmallMedium, color = ProfilerColors.textLabel)
            }
        }
    }
}

/** The one headline of the page: all the time spent in calls, and the four places it went. */
@Composable
private fun TimeSharesCard(insights: Insights) {
    val total = insights.totalMillis.coerceAtLeast(MIN_MILLIS)
    GraphCard {
        Headline(
            title = stringResource(R.string.httpstopwatch_insights_time_title),
            millis = insights.totalMillis,
            note =
            pluralStringResource(R.plurals.httpstopwatch_insights_calls, insights.calls, insights.calls) + "  ·  " +
                pluralStringResource(R.plurals.httpstopwatch_insights_apis, insights.apis, insights.apis),
        )
        ShareBar(insights.shares.map { it.millis to colorOf(it.part) })
        insights.shares.forEach { share ->
            Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                RowLabel(
                    label = share.part.label,
                    value = shortMillis(share.millis),
                    note = stringResource(R.string.httpstopwatch_graph_share, (share.millis / total * PERCENT).roundToInt()),
                    dot = colorOf(share.part),
                )
                TimeBar(average = share.millis / total, color = colorOf(share.part))
            }
        }
    }
}

@Composable
private fun SlowestCard(insights: Insights) {
    val scale = insights.slowest.maxOf { it.total.max ?: 0.0 }.coerceAtLeast(MIN_MILLIS)
    GraphCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardTitle(stringResource(R.string.httpstopwatch_insights_slowest_title))
            TimingNote(stringResource(R.string.httpstopwatch_insights_slowest_note))
        }
        insights.slowest.forEach { api ->
            val average = api.total.average ?: return@forEach
            Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                RowLabel(
                    label = stringResource(R.string.httpstopwatch_details_each_calls, api.api, api.countedCalls),
                    value = shortMillis(average),
                )
                TimeBar(
                    average = average / scale,
                    color = ProfilerColors.accent,
                    max = (api.total.max ?: average) / scale,
                    maxColor = ProfilerColors.chartRequestLight,
                )
            }
        }
    }
}

@Composable
private fun FailuresCard(insights: Insights) {
    GraphCard {
        Column(verticalArrangement = Arrangement.spacedBy(STEP_GAP)) {
            RowLabel(
                label = stringResource(R.string.httpstopwatch_insights_failed_title),
                value = stringResource(R.string.httpstopwatch_insights_of_calls, insights.failedCalls, insights.calls),
                dot = if (insights.failedCalls > 0) ProfilerColors.error else ProfilerColors.inactive,
            )
            insights.failures.forEach { failure ->
                RowLabel(label = failure.api, value = stringResource(R.string.httpstopwatch_insights_times, failure.count), note = failure.reason)
            }
        }
    }
}

@Composable
private fun ConnectionsCard(insights: Insights) {
    GraphCard {
        CardTitle(stringResource(R.string.httpstopwatch_insights_connections_title))
        if (insights.answeredCalls > 0) {
            val reused = insights.reusedConnections.toDouble() / insights.answeredCalls
            Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                RowLabel(
                    label = stringResource(R.string.httpstopwatch_insights_reused),
                    value = stringResource(R.string.httpstopwatch_insights_of_calls, insights.reusedConnections, insights.answeredCalls),
                    note = stringResource(R.string.httpstopwatch_graph_share, (reused * PERCENT).roundToInt()),
                )
                TimeBar(average = reused, color = ProfilerColors.accent)
            }
        }
        RowLabel(
            label = stringResource(R.string.httpstopwatch_insights_new_connection),
            value = shortMillis(insights.newConnectionMillis),
            note = pluralStringResource(R.plurals.httpstopwatch_insights_calls, insights.newConnections, insights.newConnections),
        )
        TimingNote(stringResource(R.string.httpstopwatch_insights_connections_note))
    }
}

@Composable
private fun DataCard(insights: Insights) {
    GraphCard {
        CardTitle(stringResource(R.string.httpstopwatch_insights_data_title))
        RowLabel(
            label = stringResource(R.string.httpstopwatch_insights_downloaded),
            value = formatSize(insights.bytes),
            note = pluralStringResource(R.plurals.httpstopwatch_insights_calls, insights.callsWithSize, insights.callsWithSize),
        )
        insights.largest?.let { call ->
            RowLabel(
                label = stringResource(R.string.httpstopwatch_insights_largest, call.api),
                value = formatSize(call.responseBytes ?: 0L),
            )
        }
        TimingNote(stringResource(R.string.httpstopwatch_insights_data_note))
    }
}

/** The parts side by side; the rows under it are its legend. */
@Composable
private fun ShareBar(parts: List<Pair<Double, Color>>) {
    val shown = parts.filter { it.first > 0 }
    Canvas(modifier = Modifier.fillMaxWidth().height(SHARE_BAR_HEIGHT).clip(RoundedCornerShape(BAR_RADIUS))) {
        if (shown.isEmpty()) return@Canvas
        val gap = PART_GAP.toPx()
        val width = size.width - gap * (shown.size - 1)
        val sum = shown.sumOf { it.first }
        var start = 0f
        shown.forEach { (millis, color) ->
            val partWidth = (width * (millis / sum)).toFloat()
            drawRect(color, topLeft = Offset(start, 0f), size = Size(partWidth, size.height))
            start += partWidth + gap
        }
    }
}

/** The colours of the details page. Download is the lighter blue: it is the second part of the request. */
private fun colorOf(part: TimePart): Color =
    when (part) {
        TimePart.CONNECTION -> ProfilerColors.chartConnection
        TimePart.SERVER -> ProfilerColors.accent
        TimePart.DOWNLOAD -> ProfilerColors.downloadShare
        TimePart.APP_CODE -> ProfilerColors.chartAppCode
    }

@Preview(widthDp = 360, heightDp = 1400)
@Composable
private fun InsightsContentPreview() {
    fun call(
        id: Long,
        api: String,
        status: Int?,
        steps: ApiTimingSteps,
    ) = ApiCallTiming(
        id = id,
        startedAtMillis = id,
        api = api,
        httpStatus = status,
        error = if (status == null) "SocketTimeoutException" else null,
        hadTokenRefresh = false,
        connection = "h2, TLSv1.3",
        url = "",
        steps = steps,
        responseBytes = 2_400,
    )
    val reused = ApiTimingSteps(send = 1.0, wait = 400.0, download = 30.0, beforeRequest = 12.0, afterAnswer = 8.0, total = 460.0)
    val calls =
        listOf(
            call(1, "POST /v1/home", 200, reused.copy(dns = 20.0, connect = 60.0, tls = 80.0, total = 620.0)),
            call(2, "GET /v1/wallet", 200, reused),
            call(3, "GET /v1/rewards", 500, reused.copy(wait = 900.0, total = 960.0)),
            call(4, "GET /v1/streaks", null, ApiTimingSteps(beforeRequest = 4.0, afterAnswer = 0.0, total = 10_000.0)),
        )
    ProfilerTheme {
        Column(modifier = Modifier.background(ProfilerColors.page).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InsightsContent(calls.insights())
        }
    }
}

private const val PERCENT = 100
private const val MIN_MILLIS = 0.001
private val SHARE_BAR_HEIGHT = 16.dp
private val PART_GAP = 2.dp
