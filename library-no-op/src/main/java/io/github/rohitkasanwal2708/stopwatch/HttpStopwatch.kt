package io.github.rohitkasanwal2708.stopwatch

import android.content.Context
import android.content.Intent
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * The HTTP Stopwatch for release builds: the same calls as the real library, and none of them does
 * anything. No call is timed, nothing is kept, there is no screen and no launcher icon.
 */
@Suppress("UNUSED_PARAMETER")
public object HttpStopwatch {
    /** Always false here. */
    @JvmStatic
    public val isAvailable: Boolean
        get() = false

    /** Always false here. */
    @JvmStatic
    public val isEnabled: Boolean
        get() = false

    /** Returns [builder] itself. */
    @JvmStatic
    public fun addTo(builder: OkHttpClient.Builder): OkHttpClient.Builder = builder

    /** Returns [client] itself. */
    @JvmStatic
    public fun attach(client: OkHttpClient): OkHttpClient = client

    /** The app's own [delegate] unchanged, or a listener that does nothing. */
    @JvmStatic
    @JvmOverloads
    public fun eventListenerFactory(delegate: EventListener.Factory? = null): EventListener.Factory = delegate ?: NoListener

    /** Passes every call on untouched. */
    @JvmStatic
    public fun interceptor(): Interceptor = Interceptor { chain -> chain.proceed(chain.request()) }

    @JvmStatic
    public fun configure(config: HttpStopwatchConfig): Unit = Unit

    @JvmStatic
    public fun setEnabled(enabled: Boolean): Unit = Unit

    @JvmStatic
    public fun mark(label: String): Unit = Unit

    /** Always false: there is no screen to open. */
    @JvmStatic
    public fun open(context: Context): Boolean = false

    /** Always null: there is no screen to open. */
    @JvmStatic
    public fun intent(context: Context): Intent? = null

    @JvmStatic
    public fun addListener(listener: HttpCallListener): Unit = Unit

    @JvmStatic
    public fun removeListener(listener: HttpCallListener): Unit = Unit

    private object NoListener : EventListener.Factory {
        override fun create(call: okhttp3.Call): EventListener = EventListener.NONE
    }
}
