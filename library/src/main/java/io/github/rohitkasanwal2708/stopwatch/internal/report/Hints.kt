package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import java.util.Locale

/** One thing in the kept calls that is worth a look, in plain words. */
internal data class Hint(
    val title: String,
    val detail: String,
)

/**
 * What stands out in the calls, the most costly first. Each hint comes from the timings alone, so
 * it says what was seen and what to check; whether to change the app is the reader's call.
 */
internal fun List<ApiCallTiming>.hints(): List<Hint> {
    val byStart = filterNot { it.hadTokenRefresh }.sortedBy { it.id }
    return (sentTwice(byStart) + oneAfterAnother(byStart) + newConnections(byStart) + slowDns(byStart) + notCompressed(byStart))
        .sortedByDescending { it.first }
        .map { it.second }
        .take(MAX_HINTS)
}

/** The same API started again within a second, while nothing else suggests the data changed. */
private fun sentTwice(calls: List<ApiCallTiming>): List<Pair<Double, Hint>> =
    calls.filter { it.httpStatus != null && it.outcome?.fromCache != true }.groupBy { it.api }.mapNotNull { (api, ofApi) ->
        val repeats = ofApi.zipWithNext().filter { (first, second) -> second.startedAtMillis - first.startedAtMillis < TWICE_WITHIN_MS }
        if (repeats.isEmpty()) return@mapNotNull null
        val wasted = repeats.sumOf { it.second.steps.total }
        wasted to
            Hint(
                title = "Sent twice: $api",
                detail =
                "${times(repeats.size)} it started again within a second of the call before. " +
                    "If nothing changed in between, one call is enough: that is ${formatMillis(wasted)} of calls that could go.",
            )
    }

/** B starts as A ends, again and again: a chain that may not need to be one. */
private fun oneAfterAnother(calls: List<ApiCallTiming>): List<Pair<Double, Hint>> {
    val chains = HashMap<Pair<String, String>, MutableList<Double>>()
    calls.forEach { first ->
        val next =
            calls.firstOrNull { it.id > first.id && it.api != first.api && it.startedAtMillis - first.endedAtMillis in 0..CHAIN_GAP_MS } ?: return@forEach
        if (first.steps.total >= CHAIN_MIN_MS && next.steps.total >= CHAIN_MIN_MS) {
            chains.getOrPut(first.api to next.api) { mutableListOf() } += minOf(first.steps.total, next.steps.total)
        }
    }
    return chains.map { (pair, saved) ->
        saved.sum() to
            Hint(
                title = "One after the other: ${pair.first}, then ${pair.second}",
                detail =
                "${times(saved.size)} the second started right when the first ended. If it does not need the first one's answer, " +
                    "sending both together saves about ${formatMillis(saved.average())} each time.",
            )
    }
}

/** Calls to one host that keep paying for a new connection. */
private fun newConnections(calls: List<ApiCallTiming>): List<Pair<Double, Hint>> =
    calls.filter { it.steps.isAnsweredByServer }.groupBy { it.host() }.mapNotNull { (host, toHost) ->
        val fresh = toHost.filter { it.steps.isNewConnection }
        if (toHost.size < NEW_CONNECTION_MIN_CALLS || fresh.size * 2 < toHost.size) return@mapNotNull null
        val cost = fresh.sumOf { it.steps.connection ?: 0.0 }
        cost to
            Hint(
                title = "New connection most of the time: $host",
                detail =
                "${fresh.size} of ${toHost.size} calls opened a new connection, about ${formatMillis(cost / fresh.size)} each for DNS, connect and TLS. " +
                    "Usual causes: a new OkHttpClient per call, calls further apart than the server keeps a connection open, or HTTP/1.1 with many calls at once.",
            )
    }

private fun slowDns(calls: List<ApiCallTiming>): List<Pair<Double, Hint>> {
    val lookups = calls.mapNotNull { it.steps.dns }.sorted()
    if (lookups.size < DNS_MIN_LOOKUPS) return emptyList()
    val median = lookups[lookups.size / 2]
    if (median < SLOW_DNS_MS) return emptyList()
    return listOf(
        lookups.sum() to
            Hint(
                title = "Slow DNS",
                detail = "Looking up the server's address took about ${formatMillis(median)} (the middle of ${lookups.size} lookups). On a good network it is under 50 ms.",
            ),
    )
}

/** A large answer that came without Content-Encoding. */
private fun notCompressed(calls: List<ApiCallTiming>): List<Pair<Double, Hint>> =
    calls
        .filter { it.isCounted && it.outcome?.fromCache != true && it.serverSays?.contentEncoding == null && (it.responseBytes ?: 0) >= LARGE_ANSWER_BYTES }
        .groupBy { it.api }
        .map { (api, ofApi) ->
            val bytes = ofApi.sumOf { it.responseBytes ?: 0 } / ofApi.size
            // Ranked below the hints that are measured in time: how much it costs depends on the network.
            ofApi.sumOf { it.steps.download ?: 0.0 } / RANK_BELOW_TIME to
                Hint(
                    title = "Not compressed: $api",
                    detail =
                    "Its answer is about ${bytesText(bytes)} and came without Content-Encoding. " +
                        "If it is text (JSON, HTML), gzip or br on the server makes it several times smaller.",
                )
        }

private fun ApiCallTiming.host(): String = url.substringAfter("://").substringBefore('/')

private fun times(count: Int): String = if (count == 1) "Once" else String.format(Locale.US, "%d times", count)

private const val MAX_HINTS = 8
private const val TWICE_WITHIN_MS = 1_000L
private const val CHAIN_GAP_MS = 30L
private const val CHAIN_MIN_MS = 50.0
private const val NEW_CONNECTION_MIN_CALLS = 4
private const val DNS_MIN_LOOKUPS = 2
private const val SLOW_DNS_MS = 100.0
private const val LARGE_ANSWER_BYTES = 20_000L
private const val RANK_BELOW_TIME = 10.0
