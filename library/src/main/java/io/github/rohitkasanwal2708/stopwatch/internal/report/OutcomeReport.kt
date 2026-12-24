package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome

/** What was special about how the call went, as lines for the numbers and the shared text. Empty for a plain call. */
internal fun ApiCallTiming.outcomeLines(): List<TimingLine> {
    val outcome = outcome ?: return emptyList()
    return buildList {
        outcome.failedIn?.let { add(TimingLine("Failed while", it.label)) }
        outcome.errorMessage?.let { add(TimingLine("Error message", it)) }
        outcome.servedFrom()?.let { add(TimingLine("Served from", it)) }
        outcome.sentText()?.let { add(TimingLine("Requests sent", it)) }
        if (outcome.failedConnects > 0) add(TimingLine("Failed connects", outcome.failedConnectsText()))
    }
}

/** The same in one line, for under the headline of the call. Null for a plain call. */
internal fun ApiCallTiming.outcomeNote(): String? {
    val outcome = outcome ?: return null
    return listOfNotNull(
        outcome.failedIn?.let { step -> "Failed while " + step.label + (outcome.errorMessage?.let { ": $it" } ?: "") },
        outcome.servedFrom()?.let { "Served from $it" },
        outcome.sentText()?.let { "Request sent $it" },
        if (outcome.failedConnects > 0) outcome.failedConnectsText() else null,
    ).joinToString("  ·  ").ifEmpty { null }
}

private fun CallOutcome.servedFrom(): String? =
    when {
        fromCache -> "the phone's disk cache, no request was sent"
        revalidated -> "the phone's disk cache, after the server said it has not changed (304)"
        else -> null
    }

/** "3 times (1 redirect, 1 retry)". Null when it was sent once, or not at all. */
private fun CallOutcome.sentText(): String? {
    if (requestsSent <= 1) return null
    val why =
        listOfNotNull(
            redirects.takeIf { it > 0 }?.let { if (it == 1) "1 redirect" else "$it redirects" },
            retries.takeIf { it > 0 }?.let { if (it == 1) "1 retry" else "$it retries" },
        ).joinToString()
    return "$requestsSent times ($why)"
}

private fun CallOutcome.failedConnectsText(): String =
    if (failedConnects == 1) "1 address did not connect" else "$failedConnects addresses did not connect"
