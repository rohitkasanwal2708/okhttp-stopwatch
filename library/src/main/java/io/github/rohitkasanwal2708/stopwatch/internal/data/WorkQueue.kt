package io.github.rohitkasanwal2708.stopwatch.internal.data

import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** One place where work runs one piece after the other, away from the thread of the API call. */
internal interface WorkQueue {
    /** False when too much work is already waiting, and then [task] is dropped. */
    fun post(task: () -> Unit): Boolean

    /** Runs [task] after [delayMillis]; the returned function cancels it. */
    fun postDelayed(
        delayMillis: Long,
        task: () -> Unit,
    ): () -> Unit
}

/**
 * A single low-priority thread that goes away when it has nothing to do. At most [capacity] tasks
 * wait: under a flood of calls the stopwatch drops timings, it never grows or slows the app.
 */
internal class BackgroundQueue(private val capacity: Int = CAPACITY) : WorkQueue {
    private val waiting = AtomicInteger()
    private val executor =
        ScheduledThreadPoolExecutor(1, QueueThreads).apply {
            setKeepAliveTime(IDLE_SECONDS, TimeUnit.SECONDS)
            allowCoreThreadTimeOut(true)
            removeOnCancelPolicy = true
        }

    override fun post(task: () -> Unit): Boolean {
        if (waiting.incrementAndGet() > capacity) {
            waiting.decrementAndGet()
            return false
        }
        executor.execute {
            waiting.decrementAndGet()
            runSafely(task)
        }
        return true
    }

    override fun postDelayed(
        delayMillis: Long,
        task: () -> Unit,
    ): () -> Unit {
        val scheduled = executor.schedule({ runSafely(task) }, delayMillis, TimeUnit.MILLISECONDS)
        return { scheduled.cancel(false) }
    }

    /** A stopwatch bug must never take the app down with it. */
    private fun runSafely(task: () -> Unit) {
        runCatching(task)
    }

    private object QueueThreads : ThreadFactory {
        override fun newThread(runnable: Runnable): Thread =
            Thread(runnable, "http-stopwatch").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
    }

    private companion object {
        const val CAPACITY = 256
        const val IDLE_SECONDS = 10L
    }
}
