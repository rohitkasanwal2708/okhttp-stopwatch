package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats

/** What the kept calls say when they are looked at together. Worked out when the page is shown. */
internal data class Insights(
    val calls: Int,
    val apis: Int,
    /** The total times of all the calls added up. */
    val totalMillis: Double,
    /** Where [totalMillis] went; the four parts add up to it. */
    val shares: List<TimeShare>,
    /** By average total time, the slowest first. */
    val slowest: List<ApiTotalStats>,
    val failedCalls: Int,
    /** The most frequent first. */
    val failures: List<FailureGroup>,
    /** Calls the server answered: only these used a connection to the end. */
    val answeredCalls: Int,
    val reusedConnections: Int,
    val newConnections: Int,
    /** DNS, connect and TLS together, averaged over the calls that opened a connection. */
    val newConnectionMillis: Double?,
    /** Sizes as they came over the network, so compressed. */
    val bytes: Long,
    val callsWithSize: Int,
    val largest: ApiCallTiming?,
)

internal enum class TimePart(val label: String) {
    CONNECTION("Connection"),

    /** Sending the request and waiting for the first byte of the answer. */
    SERVER("Waiting for server"),
    DOWNLOAD("Download"),
    APP_CODE("App code"),
}

internal data class TimeShare(
    val part: TimePart,
    val millis: Double,
)

/** Calls to one API that failed the same way. */
internal data class FailureGroup(
    val api: String,
    /** The error's name, the HTTP status, or "no answer". */
    val reason: String,
    val count: Int,
)

internal fun List<ApiCallTiming>.insights(): Insights {
    var connection = 0.0
    var server = 0.0
    var download = 0.0
    var appCode = 0.0
    forEach { call ->
        val steps = call.steps
        server += (steps.send ?: 0.0) + (steps.wait ?: 0.0)
        download += steps.download ?: 0.0
        appCode += steps.appCode
        // What is left, so that a call that failed half-way through connecting still adds up.
        connection += (steps.total - steps.request - steps.appCode).coerceAtLeast(0.0)
    }
    val failures =
        mapNotNull { call -> call.failureReason()?.let { call.api to it } }
            .groupingBy { it }
            .eachCount()
            .map { (failure, count) -> FailureGroup(api = failure.first, reason = failure.second, count = count) }
            .sortedWith(compareByDescending<FailureGroup> { it.count }.thenBy { it.api })
    val connected = mapNotNull { it.steps.connection }
    val sized = filter { it.responseBytes != null }
    return Insights(
        calls = size,
        apis = distinctBy { it.api }.size,
        totalMillis = sumOf { it.steps.total },
        shares =
        listOf(
            TimeShare(TimePart.CONNECTION, connection),
            TimeShare(TimePart.SERVER, server),
            TimeShare(TimePart.DOWNLOAD, download),
            TimeShare(TimePart.APP_CODE, appCode),
        ),
        slowest = totalsByApi().filter { it.countedCalls > 0 }.take(SLOWEST_APIS),
        failedCalls = failures.sumOf { it.count },
        failures = failures,
        answeredCalls = count { it.steps.isAnsweredByServer },
        reusedConnections = count { it.steps.isAnsweredByServer && !it.steps.isNewConnection },
        newConnections = connected.size,
        newConnectionMillis = if (connected.isEmpty()) null else connected.average(),
        bytes = sized.sumOf { it.responseBytes ?: 0L },
        callsWithSize = sized.size,
        largest = sized.maxByOrNull { it.responseBytes ?: 0L },
    )
}

private fun ApiCallTiming.failureReason(): String? =
    when {
        error != null -> error
        httpStatus == null -> "no answer"
        httpStatus >= FIRST_ERROR_STATUS -> httpStatus.toString()
        else -> null
    }

private const val SLOWEST_APIS = 5
private const val FIRST_ERROR_STATUS = 400
