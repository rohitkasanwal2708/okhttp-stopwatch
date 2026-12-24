package io.github.rohitkasanwal2708.stopwatch

import android.content.Context
import android.content.Intent
import io.github.rohitkasanwal2708.stopwatch.internal.Profiler
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * Shows what every OkHttp call of the app sent, what came back, and where its time went (DNS,
 * connect, TLS, send, wait, download and the app's own code), on a screen of its own.
 *
 * One line on the client is all an app needs:
 * ```
 * val client = OkHttpClient.Builder().addHttpStopwatch().build()
 * ```
 * Release builds use the no-op library, where the same calls do nothing.
 */
object HttpStopwatch {
    /** True in the real library, false in the no-op one. Lets a debug menu hide its button in release builds. */
    @JvmStatic
    val isAvailable: Boolean
        get() = true

    /** False while the stopwatch is turned off, in the config or with [setEnabled]. */
    @JvmStatic
    val isEnabled: Boolean
        get() = Profiler.isEnabled

    /**
     * Adds the stopwatch to [builder] and returns the builder to go on with. Call it last, right
     * before `build()`: a listener or DNS that is set after it replaces the stopwatch's.
     */
    @JvmStatic
    fun install(builder: OkHttpClient.Builder): OkHttpClient.Builder = attach(builder.build()).newBuilder()

    /**
     * Returns [client] with the stopwatch added; it keeps the same connection pool, dispatcher,
     * interceptors and listener. For a client that is built somewhere else, in a library say.
     */
    @JvmStatic
    fun attach(client: OkHttpClient): OkHttpClient = Profiler.attach(client)

    /**
     * Only the timing, for an app that sets up its client by hand. An app with a listener of its
     * own passes its factory as [delegate] and keeps getting every event. Add [interceptor] as
     * well to see the bodies of the answers.
     */
    @JvmStatic
    @JvmOverloads
    fun eventListenerFactory(delegate: EventListener.Factory? = null): EventListener.Factory = Profiler.eventListenerFactory(delegate)

    /** Copies the answers' bodies, for `OkHttpClient.Builder.addInterceptor`. Add it last. Needs [eventListenerFactory] too. */
    @JvmStatic
    fun interceptor(): Interceptor = Profiler.interceptor()

    /** Optional. Call it before the first API call; without it the defaults are used. */
    @JvmStatic
    fun configure(config: HttpStopwatchConfig) {
        Profiler.config = config
    }

    /**
     * Turns the stopwatch on or off while the app runs, whatever the config says. For a build
     * where only some people should have it: start with `enabled(false)` and turn it on for them.
     */
    @JvmStatic
    fun setEnabled(enabled: Boolean) {
        Profiler.enabledOverride = enabled
    }

    /**
     * Optional. Names what the app is doing now, such as `mark("Home opened")`: the calls that
     * start after it are shown as one group with this name on the Timeline page. It only notes
     * the time and the text, so it is safe on the main thread.
     */
    @JvmStatic
    fun mark(label: String) = Profiler.mark(label)

    /** Opens the screen, for a button in a debug menu. False when the stopwatch is off or a no-op. */
    @JvmStatic
    fun open(context: Context): Boolean = Profiler.open(context)

    /** The Intent that opens the screen, for a settings row or a notification of the app's own. Null in the no-op library. */
    @JvmStatic
    fun intent(context: Context): Intent? = Profiler.intent(context)

    /**
     * [listener] is told about every finished call, on a background thread. For a test that fails
     * when an API gets slow, or to send the numbers somewhere else.
     */
    @JvmStatic
    fun addListener(listener: HttpCallListener) = Profiler.addListener(listener)

    @JvmStatic
    fun removeListener(listener: HttpCallListener) = Profiler.removeListener(listener)
}
