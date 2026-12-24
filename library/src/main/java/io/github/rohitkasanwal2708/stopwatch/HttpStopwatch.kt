package io.github.rohitkasanwal2708.stopwatch

import android.content.Context
import io.github.rohitkasanwal2708.stopwatch.internal.Profiler
import io.github.rohitkasanwal2708.stopwatch.internal.data.ProfilerEventListenerFactory
import okhttp3.EventListener
import okhttp3.OkHttpClient

/**
 * Times every step of the app's OkHttp calls (DNS, connect, TLS, send, wait, download and the app's
 * own code) and shows them on a screen of its own, opened from the "HTTP Stopwatch" launcher icon.
 *
 * One line on the client is all an app needs:
 * ```
 * val client = HttpStopwatch.attach(OkHttpClient.Builder().build())
 * ```
 * Release builds use the no-op library, where the same calls do nothing.
 */
object HttpStopwatch {
    /**
     * The listener that does the timing, for `OkHttpClient.Builder.eventListenerFactory`. An app
     * that already has a listener of its own passes its factory as [delegate] and keeps getting
     * every event.
     */
    @JvmStatic
    @JvmOverloads
    fun eventListenerFactory(delegate: EventListener.Factory? = null): EventListener.Factory =
        ProfilerEventListenerFactory(delegate, isEnabled = { Profiler.config.enabled }, recorder = { Profiler.recorder })

    /**
     * Returns [client] with the timing added; it keeps the same connection pool, dispatcher and
     * listener. Only a client attached this way gets "Close connection" on the screen, since that
     * needs the client itself.
     */
    @JvmStatic
    fun attach(client: OkHttpClient): OkHttpClient = Profiler.attach(client)

    /** Optional. Call it before the first API call; without it the defaults are used. */
    @JvmStatic
    fun configure(config: HttpStopwatchConfig) {
        Profiler.config = config
    }

    /**
     * Optional. Names what the app is doing now, such as `mark("Home opened")`: the calls that
     * start after it are shown as one group with this name on the Timeline page. It only notes
     * the time and the text, so it is safe on the main thread.
     */
    @JvmStatic
    fun mark(label: String) = Profiler.mark(label)

    /** Opens the profiler's screen, for a debug menu. False when the profiler is off or a no-op. */
    @JvmStatic
    fun open(context: Context): Boolean = Profiler.open(context)
}
