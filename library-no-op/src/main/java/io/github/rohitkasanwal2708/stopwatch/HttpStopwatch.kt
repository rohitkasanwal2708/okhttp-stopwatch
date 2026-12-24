package io.github.rohitkasanwal2708.stopwatch

import android.content.Context
import okhttp3.EventListener
import okhttp3.OkHttpClient

/**
 * The HTTP Stopwatch for release builds: the same calls as the real library, and none of them does
 * anything. No call is timed, nothing is kept, there is no screen and no launcher icon.
 */
@Suppress("UNUSED_PARAMETER")
object HttpStopwatch {
    /** The app's own [delegate] unchanged, or a listener that does nothing. */
    @JvmStatic
    @JvmOverloads
    fun eventListenerFactory(delegate: EventListener.Factory? = null): EventListener.Factory = delegate ?: NoListener

    /** Returns [client] itself. */
    @JvmStatic
    fun attach(client: OkHttpClient): OkHttpClient = client

    @JvmStatic
    fun configure(config: HttpStopwatchConfig) = Unit

    @JvmStatic
    fun mark(label: String) = Unit

    /** Always false: there is no screen to open. */
    @JvmStatic
    fun open(context: Context): Boolean = false

    private object NoListener : EventListener.Factory {
        override fun create(call: okhttp3.Call): EventListener = EventListener.NONE
    }
}
