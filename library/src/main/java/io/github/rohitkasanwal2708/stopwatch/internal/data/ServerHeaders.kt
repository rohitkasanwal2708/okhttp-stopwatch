package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerInfo
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import okhttp3.Headers

/** Picks the few headers that explain an answer. Runs on the background queue, never on the call's thread. */
internal fun serverInfoOf(headers: Headers): ServerInfo =
    ServerInfo(
        timing = parseServerTiming(headers.values("Server-Timing")),
        server = headers.short("Server"),
        via = headers.short("Via"),
        cacheStatus = headers.short("CF-Cache-Status") ?: headers.short("X-Cache"),
        ageSeconds = headers["Age"]?.trim()?.toLongOrNull()?.takeIf { it >= 0 },
        contentEncoding = headers.short("Content-Encoding")?.takeIf { !it.equals("identity", ignoreCase = true) },
    )

/**
 * `db;dur=53.2;desc="Database", app;dur=47.2` as parts. An entry is kept when it has a time, or a
 * short description; anything that cannot be read is skipped, since the header is free text of the server.
 */
internal fun parseServerTiming(values: List<String>): List<ServerTimingPart> =
    values.asSequence()
        .flatMap { it.splitOutsideQuotes(',') }
        .mapNotNull { entry ->
            val fields = entry.splitOutsideQuotes(';').map { it.trim() }
            val name = fields.firstOrNull()?.takeIf { it.isNotEmpty() && '=' !in it } ?: return@mapNotNull null
            val millis = fields.valueOf("dur")?.toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }
            val description = fields.valueOf("desc")?.takeIf { it.isNotEmpty() && it.length <= MAX_PART_TEXT }
            if (millis == null && description == null) null else ServerTimingPart(name.take(MAX_PART_TEXT), millis, description)
        }
        .take(MAX_PARTS)
        .toList()

private fun List<String>.valueOf(key: String): String? =
    drop(1).firstOrNull { it.startsWith("$key=", ignoreCase = true) }?.substring(key.length + 1)?.trim()?.removeSurrounding("\"")

/** Splits at [separator], but not inside a quoted text such as `desc="a, b"`. */
private fun String.splitOutsideQuotes(separator: Char): List<String> {
    val parts = ArrayList<String>()
    var from = 0
    var isQuoted = false
    forEachIndexed { index, char ->
        if (char == '"') isQuoted = !isQuoted
        if (char == separator && !isQuoted) {
            parts += substring(from, index)
            from = index + 1
        }
    }
    parts += substring(from)
    return parts
}

private fun Headers.short(name: String): String? = this[name]?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_HEADER_TEXT)

private const val MAX_PARTS = 8
private const val MAX_PART_TEXT = 40
private const val MAX_HEADER_TEXT = 60
