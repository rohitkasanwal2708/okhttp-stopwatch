package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The calls as a CSV file for a spreadsheet: one row per call, oldest first, one column per step
 * in milliseconds. A step that did not happen is an empty cell, not a zero, so averages stay right.
 * Made only when the tester shares it.
 */
internal fun csvOf(calls: List<ApiCallTiming>): String {
    val startFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    return buildString {
        appendRow(CSV_START_COLUMNS + TimingStep.entries.map { it.label + " (ms)" } + CSV_END_COLUMNS)
        calls.sortedWith(compareBy({ it.startedAtMillis }, { it.id })).forEach { call ->
            val outcome = call.outcome
            appendRow(
                listOf(
                    startFormat.format(Date(call.startedAtMillis)),
                    call.api,
                    call.url,
                    call.httpStatus?.toString().orEmpty(),
                    call.error.orEmpty(),
                ) +
                    TimingStep.entries.map { step -> step.millis(call.steps)?.let { String.format(Locale.US, "%.1f", it) }.orEmpty() } +
                    listOf(
                        if (call.steps.isNewConnection) "new" else if (call.steps.isAnsweredByServer) "reused" else "",
                        call.responseBytes?.toString().orEmpty(),
                        call.serverSays?.contentEncoding.orEmpty(),
                        call.network.orEmpty(),
                        yesOrNo(call.hadTokenRefresh),
                        yesOrNo(call.isCounted),
                        outcome?.requestsSent?.toString().orEmpty(),
                        outcome?.redirects?.toString().orEmpty(),
                        outcome?.retries?.toString().orEmpty(),
                        outcome?.let { yesOrNo(it.fromCache || it.revalidated) }.orEmpty(),
                        outcome?.failedIn?.label.orEmpty(),
                        outcome?.errorMessage.orEmpty(),
                        call.responsePath().orEmpty(),
                        call.serverTimingText().orEmpty(),
                    ),
            )
        }
    }
}

private fun StringBuilder.appendRow(cells: List<String>) {
    cells.forEachIndexed { index, cell ->
        if (index > 0) append(',')
        append(cell.asCsvCell())
    }
    append("\r\n")
}

/**
 * Quoted when it holds a comma, a quote or a line break. A text that a spreadsheet would run as a
 * formula (it starts with = + - or @) gets a leading apostrophe: an error message comes from outside.
 */
private fun String.asCsvCell(): String {
    val safe = if (firstOrNull() in FORMULA_STARTS) "'$this" else this
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

private fun yesOrNo(value: Boolean): String = if (value) "yes" else "no"

private val CSV_START_COLUMNS = listOf("Started at", "API", "URL", "HTTP status", "Error")
private val CSV_END_COLUMNS =
    listOf(
        "Connection was",
        "Response size (bytes)",
        "Content encoding",
        "Network",
        "Token refresh",
        "In the averages",
        "Requests sent",
        "Redirects",
        "Retries",
        "From cache",
        "Failed while",
        "Error message",
        "Response path",
        "Server timing",
    )
private val FORMULA_STARTS = setOf('=', '+', '-', '@')
