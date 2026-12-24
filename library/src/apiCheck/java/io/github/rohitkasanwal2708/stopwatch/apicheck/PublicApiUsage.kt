package io.github.rohitkasanwal2708.stopwatch.apicheck

import android.content.Context
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatch
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import okhttp3.EventListener
import okhttp3.OkHttpClient

/**
 * Uses every public call of the HTTP Stopwatch the way an app would. The tests of the real library
 * and of the no-op library both compile this one file, so the two can never drift apart: a call
 * that exists in only one of them breaks the other's build. Add each new public call here.
 */
object PublicApiUsage {
    fun configure() {
        HttpStopwatch.configure(
            HttpStopwatchConfig.Builder()
                .enabled(true)
                .maxCalls(HttpStopwatchConfig.DEFAULT_MAX_CALLS)
                .maxCallsPerApi(HttpStopwatchConfig.DEFAULT_MAX_CALLS_PER_API)
                .saveDelayMillis(HttpStopwatchConfig.DEFAULT_SAVE_DELAY_MILLIS)
                .slowCallMillis(HttpStopwatchConfig.DEFAULT_SLOW_CALL_MILLIS)
                .showSensitiveHeaders(false)
                .addSensitiveHeader("X-Api-Key")
                .logTag(HttpStopwatchConfig.DEFAULT_LOG_TAG)
                .apiName { request -> "${request.method} ${request.url.encodedPath}" }
                .safeToRepeat { request -> request.method == "GET" }
                .tokenRefresh { request -> request.url.encodedPath.endsWith("/token") }
                .build(),
        )
    }

    fun plainListener(): EventListener.Factory = HttpStopwatch.eventListenerFactory()

    fun listenerOver(own: EventListener.Factory): EventListener.Factory = HttpStopwatch.eventListenerFactory(own)

    fun attach(client: OkHttpClient): OkHttpClient = HttpStopwatch.attach(client)

    fun mark() = HttpStopwatch.mark("Home opened")

    fun open(context: Context): Boolean = HttpStopwatch.open(context)
}
