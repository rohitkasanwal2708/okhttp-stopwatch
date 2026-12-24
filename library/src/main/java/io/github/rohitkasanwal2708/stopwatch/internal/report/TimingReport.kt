package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One "label : value" line of a call, the same in the shared text and on the details screen. */
internal data class TimingLine(
    val label: String,
    val value: String,
    val depth: Int = 0,
)

/** Everything recorded about the call, in reading order. */
internal fun ApiCallTiming.toLines(): List<TimingLine> =
    buildList {
        add(TimingLine("Started at", formatStartTime(startedAtMillis)))
        add(TimingLine("HTTP status", httpStatus?.toString() ?: "no answer"))
        error?.let { add(TimingLine("Failed", it)) }
        addAll(outcomeLines())
        if (hadTokenRefresh) add(TimingLine("Token refresh", "yes, not in the averages"))
        TimingStep.entries.forEach { step ->
            val value =
                when {
                    step != TimingStep.CONNECTION -> formatMillis(step.millis(steps))
                    steps.isNewConnection -> formatMillis(steps.connection) + "  (new connection)"
                    steps.isAnsweredByServer -> "0.0 ms  (reused connection)"
                    else -> "-"
                }
            add(TimingLine(step.label, value, step.depth))
            // The server's own split of its time, right under the wait it explains.
            if (step == TimingStep.WAIT) {
                serverSays?.timing?.forEach { add(TimingLine("Server: " + it.label, it.valueText(), step.depth + 1)) }
            }
        }
        sizeText()?.let { add(TimingLine("Response size", it)) }
        responsePath()?.let { add(TimingLine("Response path", it)) }
        network?.let { add(TimingLine("Network", it)) }
        add(TimingLine("Connection", connection.ifEmpty { "-" }))
        add(TimingLine("URL", url))
    }

/** One call as a block of text, a line per step. Made only when the call is shared. */
internal fun ApiCallTiming.toTextBlock(): String =
    buildString {
        append("API: ").append(api)
        toLines().forEach { line ->
            append('\n').append(("  ".repeat(line.depth) + line.label).padEnd(LABEL_WIDTH)).append(": ").append(line.value)
        }
    }

/** The one logcat line of a call: `POST /v1/home  200  412.3 ms  (connection reused, request 380.1, app code 32.2)  646 B  Wi-Fi`. */
internal fun ApiCallTiming.toLogLine(): String =
    buildString {
        append(api).append("  ").append(httpStatus?.toString() ?: error ?: "no answer")
        append("  ").append(formatMillis(steps.total))
        append("  (connection ").append(steps.connection?.let(::formatNumber) ?: if (steps.isAnsweredByServer) "reused" else "-")
        append(", request ").append(formatNumber(steps.request))
        append(", app code ").append(formatNumber(steps.appCode)).append(')')
        sizeText()?.let { append("  ").append(it) }
        network?.let { append("  ").append(it) }
        if (hadTokenRefresh) append("  token refresh")
    }

/** Average, min and max of every step over the calls in the list. */
internal fun List<ApiCallTiming>.summary(): ApiTimingSummary {
    val counted = filter { it.isCounted }.map { it.steps }
    val totals = counted.map { it.total }.sorted()
    return ApiTimingSummary(
        countedCalls = counted.size,
        newConnections = counted.count { it.isNewConnection },
        steps = TimingStep.entries.map { counted.statsOf(it) },
        median = if (totals.isEmpty()) null else (totals[(totals.size - 1) / 2] + totals[totals.size / 2]) / 2,
        ninetyPercentUnder = if (totals.size < MIN_CALLS_FOR_NINETY_PERCENT) null else totals[(totals.size * 9 + 9) / 10 - 1],
    )
}

/** [call] and the calls that ran while it did, in the order they started; empty when it ran alone. */
internal fun List<ApiCallTiming>.runningWith(call: ApiCallTiming): List<ApiCallTiming> {
    val others =
        filter { it.id != call.id && it.startedAtMillis < call.endedAtMillis && call.startedAtMillis < it.endedAtMillis }
    return if (others.isEmpty()) emptyList() else (others + call).sortedBy { it.id }
}

/** What "Share as text" sends: the call step by step, then the numbers of its API. */
internal fun shareTextOf(
    call: ApiCallTiming,
    summary: ApiTimingSummary,
): String =
    buildString {
        fun row(vararg cells: String) {
            append('\n').append(cells.first().padEnd(LABEL_WIDTH))
            cells.drop(1).forEach { append(it.padStart(NUMBER_WIDTH)) }
        }
        append(call.toTextBlock())
        append("\n\nAll calls to ").append(call.api)
        append("\nAverage of ${summary.countedCalls} calls, ${summary.newConnections} with a new connection")
        append("\nMedian ").append(formatMillis(summary.median))
        summary.ninetyPercentUnder?.let { append(", 90% under ").append(formatMillis(it)) }
        row("Step (ms)", "Avg", "Min", "Max")
        summary.steps.forEach { stats ->
            val numbers = listOf(stats.average, stats.min, stats.max).map { formatMillis(it).removeSuffix(" ms") }
            row("  ".repeat(stats.step.depth) + stats.step.label, *numbers.toTypedArray())
        }
    }

/** One line per API, the slowest average first; an API with no counted call has empty numbers and is last. */
internal fun List<ApiCallTiming>.totalsByApi(): List<ApiTotalStats> =
    groupBy { it.api }
        .map { (api, calls) ->
            val counted = calls.filter { it.isCounted }.map { it.steps }
            ApiTotalStats(api = api, countedCalls = counted.size, total = counted.statsOf(TimingStep.TOTAL))
        }.sortedByDescending { it.total.average ?: -1.0 }

private fun List<ApiTimingSteps>.statsOf(step: TimingStep): StepStats {
    // A step that did not happen is not a 0: a reused connection must not pull DNS down.
    val values = mapNotNull(step.millis)
    return StepStats(
        step = step,
        average = if (values.isEmpty()) null else values.average(),
        min = values.minOrNull(),
        max = values.maxOrNull(),
    )
}

internal fun formatMillis(value: Double?): String = if (value == null) "-" else String.format(Locale.US, "%,.1f ms", value)

private fun formatNumber(value: Double): String = String.format(Locale.US, "%,.1f", value)

internal fun formatSize(bytes: Long): String =
    if (bytes < BYTES_PER_KB) "$bytes B" else String.format(Locale.US, "%,.1f KB", bytes / BYTES_PER_KB.toDouble())

internal fun formatStartTime(millis: Long): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(millis))

private const val LABEL_WIDTH = 24
private const val NUMBER_WIDTH = 10
private const val BYTES_PER_KB = 1024
private const val MIN_CALLS_FOR_NINETY_PERCENT = 10
