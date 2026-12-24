package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import java.util.Locale

/**
 * The request as a `curl` command that can be pasted into a terminal and run as it is: the whole
 * URL, every header the app sent, and the body when all of it was kept.
 */
internal fun curlOf(exchange: Exchange): String {
    val parts = mutableListOf("curl -X ${exchange.method} ${exchange.url.inQuotes()}")
    exchange.requestHeaders
        .filterNot { (name, _) -> name.lowercase(Locale.US) in LEFT_OUT_HEADERS }
        .forEach { (name, value) -> parts += "-H ${"$name: $value".inQuotes()}" }
    exchange.requestBody.text?.takeIf { exchange.requestBody.note == BodyNote.COMPLETE }?.let { parts += "--data-raw ${it.inQuotes()}" }
    // Asks for a compressed answer as the app does, and prints it as text.
    parts += "--compressed"
    return parts.joinToString(" \\\n  ")
}

/** Inside single quotes a shell changes nothing, so only the quote itself needs care. */
private fun String.inQuotes(): String = "'" + replace("'", "'\\''") + "'"

/** curl writes the first four itself; the last two would get an empty "not changed" answer. */
private val LEFT_OUT_HEADERS = setOf("host", "connection", "content-length", "accept-encoding", "if-none-match", "if-modified-since")
