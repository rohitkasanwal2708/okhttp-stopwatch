package io.github.rohitkasanwal2708.stopwatch

import android.content.Context
import android.content.Intent
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchCore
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
public object HttpStopwatch {
    /** True in the real library, false in the no-op one. Lets a debug menu hide its button in release builds. */
    @JvmStatic
    public val isAvailable: Boolean
        get() = true

    /** False while the stopwatch is turned off, in the config or with [setEnabled]. */
    @JvmStatic
    public val isEnabled: Boolean
        get() = StopwatchCore.isEnabled

    /**
     * Adds the stopwatch to [builder] and returns the builder to go on with. Call it last, right
     * before `build()`: a listener or DNS that is set after it replaces the stopwatch's.
     */
    @JvmStatic
    public fun addTo(builder: OkHttpClient.Builder): OkHttpClient.Builder = StopwatchCore.addTo(builder)

    /**
     * Returns [client] with the stopwatch added; it keeps the same connection pool, dispatcher,
     * interceptors and listener. For a client that is built somewhere else, in a library say.
     */
    @JvmStatic
    public fun attach(client: OkHttpClient): OkHttpClient = StopwatchCore.attach(client)

    /**
     * Only the timing, for an app that sets up its client by hand. An app with a listener of its
     * own passes its factory as [delegate] and keeps getting every event. Add [interceptor] as
     * well to see the bodies of the answers.
     */
    @JvmStatic
    @JvmOverloads
    public fun eventListenerFactory(delegate: EventListener.Factory? = null): EventListener.Factory = StopwatchCore.eventListenerFactory(delegate)

    /** Copies the answers' bodies, for `OkHttpClient.Builder.addInterceptor`. Add it last. Needs [eventListenerFactory] too. */
    @JvmStatic
    public fun interceptor(): Interceptor = StopwatchCore.interceptor()

    /** Optional. Call it before the first API call; without it the defaults are used. */
    @JvmStatic
    public fun configure(config: HttpStopwatchConfig) {
        StopwatchCore.config = config
    }

    /**
     * Turns the stopwatch on or off while the app runs, whatever the config says. For a build
     * where only some people should have it: start with `enabled(false)` and turn it on for them.
     */
    @JvmStatic
    public fun setEnabled(enabled: Boolean) {
        StopwatchCore.enabledOverride = enabled
    }

    /**
     * Optional. Names what the app is doing now, such as `mark("Home opened")`: the calls that
     * start after it are shown as one group with this name on the Timeline page. It only notes
     * the time and the text, so it is safe on the main thread.
     */
    @JvmStatic
    public fun mark(label: String): Unit = StopwatchCore.mark(label)

    /** Opens the screen, for a button in a debug menu. False when the stopwatch is off or a no-op. */
    @JvmStatic
    public fun open(context: Context): Boolean = StopwatchCore.open(context)

    /** The Intent that opens the screen, for a settings row or a notification of the app's own. Null in the no-op library. */
    @JvmStatic
    public fun intent(context: Context): Intent? = StopwatchCore.intent(context)

    /**
     * [listener] is told about every finished call, on a background thread. For a test that fails
     * when an API gets slow, or to send the numbers somewhere else.
     */
    @JvmStatic
    public fun addListener(listener: HttpCallListener): Unit = StopwatchCore.addListener(listener)

    @JvmStatic
    public fun removeListener(listener: HttpCallListener): Unit = StopwatchCore.removeListener(listener)
}
