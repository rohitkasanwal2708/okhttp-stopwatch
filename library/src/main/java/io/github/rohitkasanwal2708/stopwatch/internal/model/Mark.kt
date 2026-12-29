package io.github.rohitkasanwal2708.stopwatch.internal.model

/** A name the app gave to a moment with `HttpStopwatch.mark("Home opened")`. */
internal data class Mark(
    val atMillis: Long,
    val label: String,
)
