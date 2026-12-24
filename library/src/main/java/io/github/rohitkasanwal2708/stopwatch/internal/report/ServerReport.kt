package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart

/** "cloudflare  ·  via 1.1 varnish  ·  cache HIT  ·  age 34 s": who answered, and from which cache. Null when the server said none of it. */
internal fun ApiCallTiming.responsePath(): String? {
    val says = serverSays ?: return null
    return listOfNotNull(
        says.server,
        says.via?.let { "via $it" },
        says.cacheStatus?.let { "cache $it" },
        says.ageSeconds?.let { "age $it s" },
    ).joinToString("  ·  ").ifEmpty { null }
}

/** "db 53.2 ms  ·  app 47.2 ms": the server's own split of the time it took. Null without a `Server-Timing` header. */
internal fun ApiCallTiming.serverTimingText(): String? =
    serverSays?.timing?.takeIf { it.isNotEmpty() }?.joinToString("  ·  ") { it.label + " " + it.valueText() }

/**
 * "614 B, gzip": the size as it came over the network, and how it was packed, so nobody takes it
 * for the size of the JSON. "not compressed" when the server sent the body as it is.
 */
internal fun ApiCallTiming.sizeText(): String? {
    val bytes = responseBytes ?: return null
    val says = serverSays ?: return formatSize(bytes)
    return formatSize(bytes) + ", " + (says.contentEncoding ?: "not compressed")
}

/** A timed part goes by its description when it has one; an untimed one keeps its name, and the description is its value. */
internal val ServerTimingPart.label: String
    get() = if (millis == null) name else description ?: name

internal fun ServerTimingPart.valueText(): String = millis?.let(::formatMillis) ?: description.orEmpty()
