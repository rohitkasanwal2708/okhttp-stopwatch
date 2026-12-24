package io.github.rohitkasanwal2708.stopwatch.internal.model

/** The steps of a call, in the order the log, the details and the averages show them. */
internal enum class TimingStep(
    val label: String,
    /** How far the step is indented under the one it is part of. */
    val depth: Int,
    val millis: (ApiTimingSteps) -> Double?,
) {
    TOTAL("Total time", 0, { it.total }),
    CONNECTION("Connection time", 1, { it.connection }),
    DNS("DNS lookup", 2, { it.dns }),
    CONNECT("TCP connect", 2, { it.connect }),
    TLS("TLS handshake", 2, { it.tls }),
    REQUEST("Request time", 1, { it.request }),
    SEND("Send request", 2, { it.send }),
    WAIT("Wait for server", 2, { it.wait }),
    DOWNLOAD("Download response", 2, { it.download }),
    APP_CODE("App code time", 1, { it.appCode }),
    BEFORE_REQUEST("Before the request", 2, { it.beforeRequest }),
    INSIDE_OKHTTP("Inside OkHttp", 2, { it.insideOkHttp }),
    AFTER_ANSWER("After the answer", 2, { it.afterAnswer }),
}

/** Null values: the step never happened in the calls that were counted. */
internal data class StepStats(
    val step: TimingStep,
    val average: Double?,
    val min: Double?,
    val max: Double?,
)

internal data class ApiTimingSummary(
    /** Calls the numbers are made of: failed calls and calls with a token refresh are left out. */
    val countedCalls: Int,
    val newConnections: Int,
    val steps: List<StepStats>,
    /** Total time of the middle call: one very slow call moves the average but not this. */
    val median: Double?,
    /** Nine in ten calls were at least this fast. Null under ten calls, where it would only repeat the slowest. */
    val ninetyPercentUnder: Double?,
)

/** The total time of one API, for comparing APIs with each other. */
internal data class ApiTotalStats(
    val api: String,
    val countedCalls: Int,
    val total: StepStats,
)
