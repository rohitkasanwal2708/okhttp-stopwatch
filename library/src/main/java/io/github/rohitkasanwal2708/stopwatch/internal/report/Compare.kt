package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming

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

/** One API before and after. A side is null when the API was not called then. */
internal data class ApiChange(
    val api: String,
    val before: ApiMedian?,
    val after: ApiMedian?,
) {
    /** Above zero is slower. Null unless the API was called on both sides. */
    val changeMillis: Double?
        get() = if (before == null || after == null) null else after.median - before.median

    val changePercent: Double?
        get() = changeMillis?.takeIf { before != null && before.median > 0 }?.let { it / (before?.median ?: 1.0) * PERCENT }
}

internal data class Comparison(
    val baseline: Baseline,
    /** APIs called on both sides first, the biggest change on top; then the ones with one side. */
    val changes: List<ApiChange>,
    /** How many APIs have both sides. The two sums below are over these. */
    val compared: Int,
    val beforeMillis: Double,
    val afterMillis: Double,
)

/**
 * One median per API, over the calls that count: answered with a 2xx and not held up by a token
 * refresh. Ordered by name, so two saves of the same calls are the same file.
 */
internal fun List<ApiCallTiming>.mediansByApi(): List<ApiMedian> =
    filter { it.isCounted }
        .groupBy { it.api }
        .map { (api, calls) ->
            val totals = calls.map { it.steps.total }.sorted()
            ApiMedian(api = api, median = (totals[(totals.size - 1) / 2] + totals[totals.size / 2]) / 2, calls = totals.size)
        }
        .sortedBy { it.api }

/** The calls that started after the baseline was set, against the baseline. */
internal fun List<ApiCallTiming>.compareWith(baseline: Baseline): Comparison {
    val after = filter { it.startedAtMillis > baseline.savedAtMillis }.mediansByApi().associateBy { it.api }
    val before = baseline.apis.associateBy { it.api }
    val changes =
        (before.keys + after.keys).map { api -> ApiChange(api = api, before = before[api], after = after[api]) }
            .sortedWith(
                compareBy<ApiChange>(
                    { if (it.changeMillis != null) 0 else if (it.before != null) 1 else 2 },
                    { -kotlin.math.abs(it.changeMillis ?: 0.0) },
                    { it.api },
                ),
            )
    val both = changes.filter { it.changeMillis != null }
    return Comparison(
        baseline = baseline,
        changes = changes,
        compared = both.size,
        beforeMillis = both.sumOf { it.before?.median ?: 0.0 },
        afterMillis = both.sumOf { it.after?.median ?: 0.0 },
    )
}

private const val PERCENT = 100
