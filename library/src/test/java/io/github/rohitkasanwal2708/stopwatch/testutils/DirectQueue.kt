package io.github.rohitkasanwal2708.stopwatch.testutils

import io.github.rohitkasanwal2708.stopwatch.internal.data.WorkQueue

/** Runs posted work at once on the calling thread, and delayed work only when the test says so. */
internal class DirectQueue : WorkQueue {
    private val delayed = mutableListOf<() -> Unit>()

    /** How many delayed tasks are waiting. */
    val waiting: Int
        get() = synchronized(delayed) { delayed.size }

    override fun post(task: () -> Unit): Boolean {
        synchronized(this) { task() }
        return true
    }

    override fun postDelayed(
        delayMillis: Long,
        task: () -> Unit,
    ): () -> Unit {
        synchronized(delayed) { delayed += task }
        return { synchronized(delayed) { delayed -= task } }
    }

    /** Lets the delay pass. */
    fun runDelayed() {
        val due = synchronized(delayed) { delayed.toList().also { delayed.clear() } }
        due.forEach { post(it) }
    }
}
