package io.github.rohitkasanwal2708.stopwatch

import okhttp3.OkHttpClient

/**
 * Adds the HTTP Stopwatch to this builder. Call it last, right before `build()`:
 * ```
 * val client = OkHttpClient.Builder().addHttpStopwatch().build()
 * ```
 */
public fun OkHttpClient.Builder.addHttpStopwatch(): OkHttpClient.Builder = HttpStopwatch.addTo(this)
