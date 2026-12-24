package io.github.rohitkasanwal2708.stopwatch.internal.model

/** An API the "Close connection" list can call again, exactly as the app last sent it. */
internal data class RepeatableApi(
    /** Same text as [ApiCallTiming.api]. */
    val api: String,
    /** The most recent call the app made. */
    val isLast: Boolean,
)
