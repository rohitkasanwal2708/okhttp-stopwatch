package io.github.rohitkasanwal2708.stopwatch.internal.model

/** The median total time of one API's counted calls. */
internal data class ApiMedian(
    val api: String,
    val median: Double,
    val calls: Int,
)

/** The medians as they were when the tester tapped "Set baseline". */
internal data class Baseline(
    val savedAtMillis: Long,
    val apis: List<ApiMedian>,
)
