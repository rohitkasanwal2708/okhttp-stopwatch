package io.github.rohitkasanwal2708.stopwatch.internal.data

import okhttp3.Call
import okhttp3.EventListener

/**
 * Adds the stopwatch's listener to each call, in front of the app's own [delegate] if it has one.
 * [recorder] is asked for only when the stopwatch is on, so a stopwatch that is off creates nothing.
 */
internal class StopwatchEventListenerFactory(
    private val delegate: EventListener.Factory?,
    private val isEnabled: () -> Boolean,
    private val recorder: () -> Recorder,
) : EventListener.Factory {
    override fun create(call: Call): EventListener {
        val theirs = delegate?.create(call) ?: EventListener.NONE
        if (!isEnabled()) return theirs
        // Whatever goes wrong in here, the app's call must go on as if the stopwatch were not there.
        return runCatching { recorder().listenerFor(call, theirs) }.getOrDefault(theirs)
    }
}
